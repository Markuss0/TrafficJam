# Phase 6 – Verkehrsmeldungen mit Foto (Stand 25.10.2026)

## Backend (fertig, committet)

- Migration 000017: `traffic_reports` (Typ, grobe Position ~100 m, Fahrtrichtung auf 10° gerundet,
  Text max. 140 Zeichen, Fotodatei, `expires_at`), `traffic_report_votes` („Noch da“/„Weg“, eine
  Stimme pro Nutzer), `user_reports.traffic_report_id` für Missbrauchsmeldungen.
- Typen: `accident` (60 Min.), `hazard` (45), `roadworks` (120), `police` (30), `jam` (30),
  `other` (45). „Noch da“ startet die Laufzeit neu (max. 4 h ab Erstellung). Ab 2 „Weg“-Stimmen,
  die die „Noch da“-Stimmen überwiegen, verschwindet die Meldung.
- Position und Richtung nimmt der Server aus dem aktuellen Standort des Meldenden (max. 5 Min.
  alt), sonst 409 `location_required`.
- Frei gewählter Ort (28.10.): `POST /traffic-reports` nimmt optional `latitude`/`longitude`
  (nur beide zusammen). Der Server prüft, dass der Ort höchstens 2 km vom aktuellen Standort
  entfernt ist (`MAX_REPORT_PLACEMENT_METERS`), sonst 400 `report_too_far`; gespeichert wird
  der Ort grob (~100 m), die Fahrtrichtung bleibt die des Meldenden. Ohne Ort wie bisher die eigene
  Position.
- Endpunkte: `GET/POST /traffic-reports`, `PUT/GET /traffic-reports/:id/photo` (rohe JPEG-Bytes,
  max. 2 MB / 1280 px, nur Ersteller in den ersten 15 Min.), `POST /traffic-reports/:id/votes`,
  `DELETE /traffic-reports/:id` (nur eigene), `POST /traffic-reports/:id/report` (Missbrauch).
- Sichtbar: eigene Meldungen plus fremde im Nearby-Radius, ohne blockierte Nutzer; gleiche
  Fahrtrichtung zuerst (`sameDirection`).
- Foto: Die App verkleinert auf max. 1280 px; der Server prüft die Größe und entfernt alle
  Metadaten-Segmente (EXIF inkl. GPS, XMP, ICC, Kommentare) ohne Bildbibliothek
  (`backend/src/reports/photo.ts`). Ablage unter `backend/uploads/reports` (nicht in Git,
  `REPORT_PHOTO_DIR` überschreibbar).
- Socket.IO `traffic-report:changed` `{ reportId }` an Fahrer in der Nähe → App lädt neu.
- Neue Meldung nahe einer aktiven Stau-Gruppe → Systemnachricht „⚠️ X meldet: Unfall – „…““.
- Rate-Limit 5 Meldungen / 10 Min. pro Nutzer. Aufräum-Job löscht Meldungen 24 h nach Ablauf
  und verwaiste Fotos.
- Testdaten: `npm.cmd run dev:jam-seed` legt zusätzlich 3 Meldungen („TESTDATEN: …“, Baustelle mit
  Beispielfoto `backend/dev-assets/test-report-photo.jpg`) neben den Fahrer; `-- --remove` löscht sie.

## Android (fertig, committet; am Handy noch nicht geprüft)

- Oranger runder Melden-Button (Warndreieck) über dem Zentrieren-Button. Während der Fahrt
  (gleiche Regel wie Chat-Eingabe, `ChatInputPolicy`) erscheint nur der Hinweis „Du fährst gerade“
  mit „Ich bin Beifahrer“.
- Melden-Sheet (`ui/report/ReportSheets.kt`): 6 große Typ-Kacheln mit Emoji und Farbe, optional Foto
  („📷 Aufnehmen“ über Kamera-Intent + FileProvider, ohne Kamera-Berechtigung; „🖼 Galerie“ über
  den Photo Picker, ohne Speicher-Berechtigung) und Kurztext (140 Zeichen). Das Foto wird auf
  max. 1280 px verkleinert, gedreht und neu als JPEG kodiert (damit fallen EXIF/GPS weg).
- Karte: Meldungen als runde Icons mit Spitze, Gegenrichtung blass. Filter-Chip „Meldungen“.
- Ort wählen (28.10.): Der Melden-Button zeigt zuerst eine Stecknadel in der Kartenmitte (Start =
  eigene Position, Zoom 15) und einen orangen 2-km-Kreis. Man verschiebt die Karte unter der Nadel,
  das Panel „Wo ist es?“ zeigt „ca. X m von dir“ bzw. „Zu weit weg“; „Hier melden“ öffnet das
  Melden-Sheet. Unter 50 m Abstand wird einfach die eigene Position verwendet
  (`ui/report/ReportPlacement.kt`). Die Fahrsperre gilt unverändert (Button und „Hier melden“).
  Am Handy geprüft: Nadel sitzt auf der eigenen Position, Verschieben zeigt die Entfernung.
- Detail-Sheet: Typ, „vor X Min.“, Entfernung, Melder, Text, Foto, Anzahl „Noch da“/„Weg“, große
  Buttons „👍 Noch da“ / „👋 Weg“ (nur im Stillstand/Beifahrer), eigene Meldung löschen,
  „Meldung als Missbrauch melden“.
- Aktualisierung: alle 20 s und sofort bei `traffic-report:changed`.

## Meldung per Sprache (28.10.)

- App: blauer Mikrofon-Knopf über dem Melden-Button, auch während der Fahrt (nur ein Tipp, dann
  sprechen). Spracherkennung des Handys (`RecognizerIntent`, Gerätesprache, keine
  Mikrofon-Berechtigung nötig). Antwort wird vorgelesen (`SpokenFeedback`, TextToSpeech in der
  Sprache der Antwort). Bei „unklar“ liest die App die Rückfrage vor und hört wieder zu, höchstens
  3 Antworten pro Meldung (`ui/report/VoiceReport.kt`).
- Server: `POST /traffic-reports/voice` `{ turns: [..] }` (1–3 Sätze, je max. 300 Zeichen,
  optional `latitude`/`longitude` wie bei normalen Meldungen). Antwort 201
  `{ status: "created", report, language, source }` oder 200
  `{ status: "unclear", question, language }` (nichts gespeichert).
- Erkennung (`backend/src/reports/voice-classifier.ts`): Hauptweg Claude Haiku 5.5
  (`claude-haiku-5-5`, offizielles SDK `@anthropic-ai/sdk`, structured output per JSON-Schema,
  effort low). Die KI bekommt nur die gesprochenen Sätze (keine Position, kein Name, keine ID) und
  liefert Typ-Code (6 Typen oder `unclear`), Sprache (ISO 639-1), kurze Beschreibung und
  Ortshinweis in der gesprochenen Sprache sowie bei Unklarheit eine Rückfrage. Gespeichert werden
  Typ-Code und Text „Beschreibung – Ortshinweis“ im Original (max. 140 Zeichen).
- Ohne `ANTHROPIC_API_KEY` in `backend/.env` (Zeile ist leer vorbereitet) oder bei API-Fehlern:
  Stichwort-Erkennung de/en/tr/hr-bs-sr/hu/it/sl/cs/pl. „Stau“ + ein genauerer Typ ergibt den
  genaueren Typ, sonst bei mehreren Treffern Rückfrage statt raten. Der Server meldet beim Start,
  welcher Weg aktiv ist (der Schlüssel selbst wird nie ausgegeben).
- Rate-Limit: 10 Sprach-Erkennungen / 10 Min. pro Nutzer, dazu das normale Meldungs-Limit.
- Am Handy geprüft: Knopf öffnet die Google-Spracheingabe „Was möchtest du melden?“ auf Deutsch
  (Österreich). Ein echter gesprochener Test steht noch aus.

## Testen

1. Server läuft (`TrafficJam Server starten.bat`), `npm.cmd run dev:jam-seed` läuft.
2. App öffnen: neben dir erscheinen 3 Test-Meldungen (🚧 Baustelle mit Foto, 💥 Unfall, 👮 Polizei).
3. 🚧 antippen → Foto, Text, „Noch da“/„Weg“.
4. Oranger Button → Typ wählen → optional Foto/Text → „… melden“. In der Stau-Gruppe erscheint
   „⚠️ … meldet: …“.

## Am Handy geprüft (25.10.)

- Melden-Button, 3 Test-Meldungen auf der Karte, 🚧 öffnet das Detail-Sheet mit Testfoto.
- Fix: Das Schild „Stau · N“ lag über den Meldungen und fing Tipps ab. Jetzt liegen Meldungen
  (zIndex 3.5) und Fahrer über dem Schild (0.5); Meldungs-Icons haben einen größeren Trefferbereich.
- Fix: `dev:jam-seed` legt abgelaufene Test-Meldungen neu an (vorher nach 2 h Pause weg).

## Offen

- Push für Meldungen in Fahrtrichtung (bewusst noch nicht, um Ablenkung zu vermeiden).
