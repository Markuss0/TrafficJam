# Server ins Internet bringen mit Railway – Schritt für Schritt

Railway ist ein Dienst, der unseren Server und die Datenbank im Internet laufen lässt. Dann
funktioniert die App überall, nicht nur zu Hause am PC. Der Server ist dafür schon vorbereitet.

## Was schon fertig ist

- `backend/railway.json`: Railway baut den Server (`npm run build`), richtet vor jedem Start die
  Datenbank ein bzw. bringt sie auf den neuesten Stand (`node dist/db/migrate.js`, inklusive
  PostGIS) und startet dann den Server (`node dist/index.js`).
- Gesundheits-Check: Railway fragt `/health` ab. Antwortet der Server nicht, bleibt die alte
  Version online.
- Auf Railway hört der Server automatisch auf die richtige Adresse und den Port, den Railway
  vorgibt. HTTPS (das Schloss im Browser) macht Railway selbst – wir müssen nichts einrichten.
- Die Datenbank-Verbindung kommt über eine einzige Variable `DATABASE_URL`.

## 1. Konto anlegen

1. Auf <https://railway.com> mit dem GitHub-Konto anmelden (das musst du selbst machen).
2. Für einen Server, der dauerhaft läuft, braucht man meist den kleinen Bezahlplan (ca. 5 $ im Monat).

## 2. Datenbank anlegen

1. Neues Projekt → **Deploy a Template** → nach **PostGIS** suchen und auswählen.
   Wichtig: Die normale „PostgreSQL“-Datenbank reicht nicht, wir brauchen PostGIS für die Karte.
2. Warten, bis die Datenbank grün ist.

## 3. Server hinzufügen

1. Im selben Projekt → **New** → **GitHub Repo** → das Traffic-Jam-Repository wählen.
   (Dafür muss der Code auf GitHub liegen. Ich pushe nichts – das machst du bzw. sagst du mir.)
2. Beim Server unter **Settings**:
   - **Root Directory**: `backend`
   - **Branch**: der Branch, der online laufen soll
3. Unter **Settings → Networking → Generate Domain** klicken. Du bekommst eine Adresse wie
   `https://traffic-jam-production.up.railway.app`.

## 4. Variablen eintragen

Beim Server unter **Variables**. Werte trägst nur du dort ein – niemals in den Code oder in den Chat.

| Name | Pflicht? | Was hinein kommt |
| --- | --- | --- |
| `DATABASE_URL` | ja | Verweis auf die Datenbank: über **Add Reference** die `DATABASE_URL` der PostGIS-Datenbank wählen |
| `VOICE_UPLOAD_DIR` | ja | Ordner für Sprachnachrichten auf dem Speicher aus Schritt 5, z. B. `/data/voice` |
| `REPORT_PHOTO_DIR` | ja | Ordner für Fotos von Meldungen, z. B. `/data/report-photos` |
| `ADMIN_EMAILS` | empfohlen | Deine E-Mail-Adresse (darf „Meldungen prüfen“ sehen), mehrere mit Komma |
| `ANTHROPIC_API_KEY` | nein | Schlüssel für die KI (bessere Filter und Spracherkennung der Meldungen). Ohne ihn läuft alles mit der Wortliste |
| `JAM_GROUP_CLOSE_HOURS` | nein | Nach wie vielen Stunden sich eine Stau-Gruppe auflöst (Standard 10) |

Nicht nötig auf Railway: `HOST`, `PORT`, `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`,
`DB_PASSWORD`, `DB_SSL`. `RELAXED_AUTH_FOR_TESTING` **nie** online setzen.

## 5. Speicher für Sprachnachrichten und Fotos

Ohne Speicher wären Sprachnachrichten und Fotos nach jedem Neustart weg.

1. Beim Server → Rechtsklick → **Attach Volume**.
2. **Mount Path**: `/data`

## 6. Starten und prüfen

1. Railway startet nach dem Speichern von selbst (**Deploy**). Im Log sieht man zuerst die
   Datenbank-Einrichtung, dann „Traffic Jam backend listening …“.
2. Im Browser `https://<deine-adresse>/health` öffnen. Steht dort `"status":"ok"`, läuft alles.

## 7. App auf den Online-Server umstellen

1. In der Datei `local.properties` (im Projektordner, wird nicht hochgeladen) diese Zeile eintragen:
   `API_BASE_URL=https://<deine-adresse>/` (mit `/` am Ende).
2. App neu bauen und aufs Handy spielen – das kann ich machen, sobald die Adresse da ist.
3. Ab jetzt braucht das Handy kein USB-Kabel und keinen laufenden PC mehr.

## Wenn etwas nicht geht

- **Deploy rot, „extension postgis is not available“** → es wurde die normale PostgreSQL statt
  PostGIS genommen (Schritt 2).
- **Health-Check schlägt fehl** → im Log nach `DATABASE_URL` schauen; meist fehlt der Verweis aus Schritt 4.
- **Sprachnachrichten weg nach Neustart** → Speicher aus Schritt 5 fehlt oder die Ordner zeigen nicht nach `/data`.
