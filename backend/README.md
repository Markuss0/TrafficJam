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

Lokale Konfiguration kann später in `backend/.env` abgelegt werden. Diese Datei wird nicht versioniert; `.env.example` dokumentiert die erlaubten Werte. Das automatische Laden einer `.env`-Datei wird zusammen mit der späteren Konfigurationsbibliothek ergänzt.
