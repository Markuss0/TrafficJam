# Phase 7 – Sicherheit & Datenschutz (Stand 25.10.)

## Zustimmung beim ersten Start

- Nach dem Login prüft die App `GET /me/privacy`. Ist keine Zustimmung zur aktuellen Version
  gespeichert, erscheint statt der Karte der Bildschirm „Deine Daten bei Traffic Jam“
  (`ui/privacy/PrivacyScreens.kt`): Standort, Chats, Meldungen/Fotos, Löschen – in einfachen Worten.
- „Datenschutzerklärung lesen“ zeigt einen **Entwurf** (Platzhalter für Betreiber, Kontakt, Hosting –
  vor dem Livegang rechtlich prüfen lassen).
- „Zustimmen und weiter“ → `PUT /me/privacy { version }`. Gespeichert in `users.privacy_consent_version`
  und `users.privacy_consent_at` (Migration 000018). Ohne Zustimmung startet die Haupt-App nicht, also
  auch keine Standortfreigabe. Wird `CURRENT_PRIVACY_VERSION` (`backend/src/privacy/types.ts`)
  erhöht, müssen alle erneut zustimmen.
- Der Server erzwingt die Zustimmung bei `PUT /me/location` bewusst nicht, damit Test-Skripte
  (Lena, Jam-Seed) weiterlaufen. Die Sperre sitzt in der App.

## Tab „Ich“ → Datenschutz

- „Meine Daten herunterladen“: `GET /me/data-export` liefert JSON (Konto, Profil, letzte Position,
  Anfragen, Chatnachrichten, Spiele, Stau-Gruppen und -Nachrichten, Meldungen, Abstimmungen,
  Blockierungen, eigene Meldungen über Nutzer, Geräte). Die App speichert es über den
  System-Dateidialog als `trafficjam-daten.json` (keine Speicher-Berechtigung nötig).
- „Konto löschen“: Dialog mit Erklärung und Passwort → `POST /me/delete-account { password }`.
  Löscht `users` und per `ON DELETE CASCADE` alles Weitere; Sprachdateien und Meldungsfotos werden
  sofort von der Platte entfernt. Chats werden auch für den Chatpartner gelöscht (steht so im Dialog).
  Falsches Passwort → 403; Versuche begrenzt wie beim Login (10 Fehlversuche / 15 Min.).

## Standort-Datensparsamkeit (geprüft, schon vorhanden)

- Nur aktuelle Position (`current_driver_locations`), kein Verlauf.
- Löschung 15 Min. nach dem letzten Update (`LocationCleanupJob`), sofort bei „unsichtbar“ und Abmelden.
- Andere sehen nur gerundete Positionen (Raster ca. 50–150 m), Meldungen und Stau-Gruppen nur grob.

## Sicherheits-Grundlagen

- Neu: `MessagingRateLimiter` – pro Sitzung max. 10 Chat-Anfragen / 10 Min. und 30 Nachrichten
  (Text oder Sprache, privat oder Gruppe) pro Minute → 429.
- Schon vorhanden: Login/Registrierung begrenzt, 5 Meldungen / 10 Min., JSON max. 16 KB,
  Nachrichten max. 1000 Zeichen, Meldungstext 140, Profilbild max. 2 MB (JPEG/PNG/WebP),
  Meldungsfoto max. 2 MB (neu kodiert, ohne EXIF), Sprachnachricht max. 1 MB / 60 s.
- Lockere Test-Regeln bei der Registrierung nur mit `RELAXED_AUTH_FOR_TESTING=true` in `backend/.env`.

## Testen

1. App öffnen → Zustimmungs-Bildschirm → „Zustimmen und weiter“ → Karte wie gewohnt.
2. Tab „Ich“ → „Meine Daten herunterladen“ → Speicherort wählen → Datei ansehen.
3. „Konto löschen“ nur mit einem Testkonto ausprobieren.

## Offen

- Datenschutzerklärung mit echten Angaben füllen und rechtlich prüfen lassen.
- Am Handy: Zustimmung, Export und Löschen von George durchklicken lassen.
