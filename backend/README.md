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
