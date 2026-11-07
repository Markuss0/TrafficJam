# Traffic Jam – To-do-Liste

Stand: 31.10.2026. Neue Ideen bitte einfach unten anhängen. Erledigtes mit `[x]` abhaken.

## Als Nächstes (vereinbarte Reihenfolge)

- [x] **Mehrsprachigkeit:** alle App-Texte in `strings.xml`, Deutsch als Basis, dann Englisch,
      Italienisch, Ungarisch, Slowenisch, Kroatisch, Tschechisch, Polnisch, Türkisch
      (maschinell übersetzt, von Muttersprachlern prüfen lassen). Server-Fehler als Codes,
      Texte in der App. Meldungstypen und Kennzeichen-Duell mitübersetzen.
- [x] **App-Sprache wählbar** im Tab „Ich“ (Standard: Handy-Sprache, auch in den
      Android-Einstellungen sichtbar).
- [x] **Profilfeld „Ich spreche“:** mehrere Sprachen (bis 6), im Fahrer-Fenster als Kürzel
      (z. B. DE EN HR).
- [x] **Android Auto ausschalten** (nur Handy-Version) – 30.10.: Manifest-Einträge und automotive_app_desc entfernt.
- [x] **Kein Firebase:** Nachrichten nur bei offener App – 30.10.: Firebase-Bibliothek, Dienst und Push-Token aus der App entfernt.
- [ ] **Bestätigungs-Mail und „Passwort vergessen“** (SMTP über Env-Variablen, später
      World4You-SMTP).
- [x] **Railway-Deployment** vorbereiten – 31.10.: `docs/railway-anleitung.md`.

## Für morgen (1.11.)

- [x] Ganz Europa vorbereiten: weitere Sprachen (z. B. Französisch, Spanisch, Niederländisch, Rumänisch).
- [x] Aus OpenStreetMap nur das Nötige holen: Rastplätze, Lkw-Parkplätze, Tankstellen auf der Karte.
- [x] Für den Verkauf: AGB und Impressum – Entwurf in `docs/recht/`.
- [ ] AGB und Impressum ausfüllen (Name, Adresse …) und von einem Anwalt prüfen lassen; danach in der App verlinken.

### Ganz Europa (später)
- [ ] Nutzer Land für Land gewinnen (Staus, Funk und Chats brauchen genug Leute pro Land).
- [ ] Offizielle Meldungen pro Land (siehe „Offizielle Verkehrsdaten“).
- [ ] Bei vielen Nutzern: größerer Railway-Plan, eigener OpenStreetMap-/Overpass-Server oder bezahlter Anbieter.
- [ ] Datenschutz (DSGVO) gilt EU-weit gleich – beim Start in neuen Ländern Datenschutzerklärung prüfen.
- [ ] Später prüfen: Google Maps durch OpenStreetMap-Karten ersetzen (Kosten sparen).

## Für George zu erledigen

- [ ] Anthropic-API-Schlüssel in `backend/.env` hinter `ANTHROPIC_API_KEY=` eintragen und den
      Server neu starten. Dann prüft die KI Chat und Funk genauer.
- [ ] Funk einmal echt im Auto ausprobieren.
- [ ] Railway-Konto anlegen (Anleitung: `docs/railway-anleitung.md`).

- [ ] Offizielle Verkehrsmeldungen klären: ASFINAG fragen (office@asfinag.at), ob die Meldungen in der
      App gezeigt werden dürfen, bzw. Zugang beantragen; für Deutschland bei der „Mobilithek“ registrieren.
      Zugang/Schlüssel danach selbst in  eintragen.

## Ideen für später

### Funk
- [x] Echte CB-Frequenzen als Anzeige (z. B. „Kanal 19 · 27,185 MHz“).
- [ ] Sprechen über eine Bluetooth-Taste am Lenkrad bzw. Headset-Taste.
- [x] Trucker-Kanäle beim Start vorschlagen (z. B. „Trucker A2“).
- [ ] Funk im Hintergrund (passt aktuell nicht zu „nur bei offener App“).
- [ ] Bluetooth-Knopf zum Ankleben ans Lenkrad (gleiche Technik wie die Lenkrad-Taste).
- [ ] Sprachstart mit Wort „Funk“ (Mikrofon hört dauernd mit: Akku und Datenschutz prüfen).
- [ ] Einmal antippen statt halten, Ende automatisch bei Stille.
- [ ] Live-Funk: Die anderen hören schon während des Sprechens mit (viel Arbeit, Filter schwieriger).
- [ ] Funk über Android Auto (erst prüfen, ob Google das für diese App-Art erlaubt).
- [ ] Funk direkt von Handy zu Handy ohne Internet (nur ca. 100 m, zwischen fahrenden Autos unzuverlässig; nicht empfohlen).
- [ ] Frage nach dem Sprachpaket (62 MB) nach einem Funkspruch entfernen? Sie kann auch beim Fahren aufgehen.
      Ohne das Paket prüft der Filter den Funk nicht.

### Verständigung neben dem Funk
Nur Ideen, noch nichts davon ist entschieden.
- [ ] Schnell-Meldungen per Fingertipp („Danke“, „Achtung, Unfall vorne“, „Spur frei?“).
- [ ] Grüße auf der Karte: Fahrer antippen und ein Winken oder Hupen schicken.
- [ ] Nachrichten automatisch vorlesen und per Stimme antworten.
- [ ] Gruppen-Telefonat in der Stau-Gruppe.
- [ ] Sprach-Anruf 1:1 zwischen zwei Fahrern (Funk bleibt zusätzlich; Anrufe nicht aufzeichnen).
- [ ] Sprach-Raum in der Stau-Gruppe: rein, zuhören, mitreden.
- [ ] Sprachnachricht auch als Text: selbst wählen, ob hören oder lesen.
- [ ] Stau-Umfrage („Wer sieht schon den Unfall?“, Antwort Ja oder Nein).
- [ ] Hilfe-Ruf an Fahrer in der Nähe („Panne, brauche Hilfe“, „Wasser benötigt“).
- [ ] Text-Raum nur für Beifahrer, damit der Fahrer nicht tippen muss.
- [ ] Stau-Pinnwand: kurze Tipps oben in der Gruppe („Ausfahrt 12 ist frei“).

### Stau
- [ ] Gruppe durch Stau-Meldung: Anfangswerte wie „100 m“ und „ca. 1 Autos“ ausblenden, bis echte Daten da sind.
- [ ] **Wie lange dauert der Stau?** Geschätzte Zeit bis zum Stauende anzeigen (z. B. „ca. 12 Min.“),
      aus Staulänge und Tempo der Fahrer in der Stau-Gruppe; später auch, ob sich der Stau auflöst.
- [ ] **Wie viele Autos stehen im Stau?** Schätzung aus Staulänge und Fahrstreifen (ca. 7–8 m pro Auto
      und Spur), nicht nur die Traffic-Jam-Fahrer. Dazu: Länge, Tempo, seit wann der Stau besteht.

### Offizielle Verkehrsdaten
- [ ] Österreich (ASFINAG) und Deutschland (Mobilithek) anbinden, sobald die Erlaubnis da ist:
      Meldungen als eigener Marker „Offizielle Meldung“ mit Quellenangabe, zwischengespeichert.
- [ ] Später Nachbarländer (Italien, Slowenien, Ungarn, Tschechien, Slowakei, Schweiz), wenn dort Nutzer
      sind; pro Land Registrierung und Nutzungsbedingungen prüfen (App soll verkauft werden).
- [ ] Inoffizielle Autobahn-API (verkehr.autobahn.de) nur nutzen, wenn eine klare Lizenz gefunden wird.

### Für Trucker
- [ ] Hinweise auf Rastplätze und Lkw-Parkplätze.

### Meldungen und Fotos
- [ ] Foto im Stau erlauben, wenn man sehr langsam ist, und erst bei echter Fahrt sperren
      (Entscheidung offen, Sicherheit beachten).

### Meldungen per Sprache
- [ ] Blauen Mikrofon-Knopf wieder einbauen, ohne Google-Fenster (31.10. entfernt; Server-Teil ist noch da).

### KI
- [ ] Zusammenfassung des Gruppen-Chats per KI („Was ist im Stau los?“).
