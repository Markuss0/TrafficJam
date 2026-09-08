# Traffic Jam Backend

Minimaler Node.js-/TypeScript-Startpunkt für Phase 2.

## Lokale Verwendung

```powershell
npm install
npm test
npm start
```

Nach dem Start antwortet `GET http://127.0.0.1:3000/health` mit:

```json
{ "status": "ok" }
```

## Datenbankmigrationen

1. `.env.example` als `.env` kopieren und lokale Datenbankwerte eintragen.
2. PostGIS einmalig in `traffic_jam` aktivieren: `CREATE EXTENSION postgis;`
3. Migrationen ausführen:

```powershell
npm run migrate:up
```

Der Runner führt neue SQL-Dateien aus `migrations/` geordnet aus. Version und Prüfsumme
werden in `schema_migrations` gespeichert. Bereits ausgeführte Migrationen laufen nicht
erneut; nachträglich veränderte Migrationen werden abgelehnt. `.env` wird nicht versioniert.

## Registrierung und Login

### Registrierung

`POST /auth/register`

```json
{
  "email": "driver@example.com",
  "username": "TestDriver",
  "password": "mindestens 12 Zeichen"
}
```

### Login

`POST /auth/login`

```json
{
  "email": "driver@example.com",
  "password": "mindestens 12 Zeichen"
}
```

Beide Endpunkte liefern Profildaten, ein einmalig sichtbares Zugriffstoken und dessen
Ablaufzeit. Die Sitzung ist 30 Tage gültig; in PostgreSQL wird nur der SHA-256-Hash des
Tokens gespeichert. Passwörter werden mit Scrypt und individuellem Salt gespeichert.

### Geschützte Profilendpunkte

Das Zugriffstoken wird als HTTP-Header übertragen:

```text
Authorization: Bearer ACCESS_TOKEN
```

- `GET /me` gibt das eigene Profil zurück.
- `PATCH /me` ändert `username` und/oder `visibilityEnabled`.
- `POST /auth/logout` widerruft die aktuelle Sitzung und antwortet mit Status 204.

Ein realer lokaler Authentifizierungs-Smoke-Test kann mit `npm run smoke:auth` gestartet
werden. Sein temporäres Testkonto wird am Ende automatisch wieder gelöscht.
