# Traffic Jam – Entwicklungsumgebung einrichten

Diese Anleitung richtet einen zweiten Windows-PC für Android-App, Backend, PostgreSQL/PostGIS,
Socket.IO und Firebase Cloud Messaging ein. Secrets und lokale Konfigurationen werden nicht
über Git geteilt.

## 1. Voraussetzungen

- Git
- Android Studio mit Android SDK 37 und JDK 25 (siehe `gradle/gradle-daemon-jvm.properties`)
- Node.js 22 oder neuer
- PostgreSQL mit PostGIS
- Ein Android-Gerät mit aktiviertem USB-Debugging oder ein Emulator
- Zugriff auf dasselbe Firebase- und Google-Maps-Projekt

Repository klonen und öffnen:

```powershell
git clone <REPOSITORY-URL> C:\TrafficJam
cd C:\TrafficJam
```

## 2. Android lokal konfigurieren

Im Projektstamm `local.properties` anlegen. Die PC-IP muss vom Smartphone im selben Netzwerk
erreichbar sein; `127.0.0.1` zeigt auf dem Smartphone auf das Smartphone selbst.

```properties
sdk.dir=C\:\\Users\\NAME\\AppData\\Local\\Android\\Sdk
MAPS_API_KEY=EIGENER_MAPS_KEY
API_BASE_URL=http://192.168.1.123:3000/
```

Die Windows-Firewall muss eingehende TCP-Verbindungen auf Port 3000 im privaten Netzwerk
zulassen. `local.properties` wird nicht eingecheckt.

Android prüfen:

```powershell
./gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

## 3. PostgreSQL und PostGIS

Eine Datenbank und einen eingeschränkten lokalen Benutzer anlegen. Beispielwerte dürfen an die
lokale Installation angepasst werden:

```sql
CREATE USER traffic_jam_app WITH PASSWORD 'EIN_LOKALES_SICHERES_PASSWORT';
CREATE DATABASE traffic_jam OWNER traffic_jam_app;
```

Danach mit der Datenbank `traffic_jam` verbinden und PostGIS aktivieren:

```sql
CREATE EXTENSION IF NOT EXISTS postgis;
```

## 4. Backend konfigurieren und starten

```powershell
cd C:\TrafficJam\backend
Copy-Item .env.example .env
npm.cmd install
```

In `backend/.env` mindestens `HOST`, `PORT` und die lokalen `DB_*`-Werte setzen. Damit ein
physisches Smartphone zugreifen kann:

```dotenv
HOST=0.0.0.0
PORT=3000
DB_HOST=127.0.0.1
DB_PORT=5432
DB_NAME=traffic_jam
DB_USER=traffic_jam_app
DB_PASSWORD=EIN_LOKALES_SICHERES_PASSWORT
```

Migrationen, Tests und Start:

```powershell
npm.cmd run migrate:up
npm.cmd test
npm.cmd run build
npm.cmd start
```

Prüfung im Browser: `http://localhost:3000/health` muss `{"status":"ok"}` liefern.

## 5. Firebase Push einrichten

FCM selbst ist kostenlos. Jeder Entwickler benötigt Zugriff auf das Firebase-Projekt.

1. In der Firebase Console eine Android-App mit Paketnamen `com.example.trafficjam` anlegen.
2. `google-services.json` herunterladen und lokal als `app/google-services.json` ablegen.
3. Unter Projekteinstellungen > Dienstkonten einen privaten Schlüssel für das Backend erzeugen.
4. Die Service-Account-Datei außerhalb des Repositorys sicher speichern.
5. In `backend/.env` ergänzen:

```dotenv
FIREBASE_PROJECT_ID=deine-firebase-projekt-id
GOOGLE_APPLICATION_CREDENTIALS=C:\sicherer\pfad\firebase-service-account.json
```

`google-services.json`, `.env` und Service-Account-Dateien sind durch `.gitignore` geschützt.
Ohne Firebase-Dateien bleiben normale lokale Builds möglich; Push ist dann deaktiviert.

Nach dem Hinzufügen von `google-services.json` die App neu bauen und installieren. Ab Android 13
fragt die App nach der Benachrichtigungsberechtigung. Nach dem Login registriert sie ihr
Gerätetoken beim Backend.

## 6. Zwei-Geräte-Test

1. Backend auf dem PC starten.
2. Auf beiden Geräten dieselbe neue APK installieren und verschiedene Konten verwenden.
3. Beide Geräte müssen den PC über die in `API_BASE_URL` eingetragene IP erreichen.
4. Standortfreigabe und Sichtbarkeit aktivieren; beide Nutzer nahe genug simulieren/platzieren.
5. Auf Gerät A eine Nachrichtenanfrage an Gerät B senden.
6. Gerät B sollte bei geöffneter App das Socket-Ereignis und im Hintergrund eine
   Push-Benachrichtigung erhalten.

7. Auf Gerät B unter „Anfragen“ annehmen; Gerät A erhält eine Benachrichtigung und findet den
   Chat unter „Chats“. Nachrichten erscheinen bei geöffneter App sofort, sonst als Push.
8. Während der Fahrt (oder im GPS-Test mit 30 km/h) ist das Eingabefeld gesperrt, bis man
   „Ich bin Beifahrer“ bestätigt oder ca. 30 Sekunden steht.
9. Blockieren/Melden ist im Fahrer-Popup auf der Karte und im Chat unter „Mehr“ erreichbar;
   Entblocken unter „Mein Profil“ > „Blockierte Nutzer“.
10. Im Chat unter „Mehr“ > „Spielen“ Tic-Tac-Toe oder Vier gewinnt wählen; das andere Gerät
    nimmt die Einladung an. Wer einlädt, beginnt. Züge sind nur im Stillstand oder als
    Beifahrer möglich.
11. Ein Tipp auf eine Push-Benachrichtigung öffnet direkt den Chat bzw. den Anfragen-Bildschirm.

## 7. Codex CLI für einen neuen Entwickler

Codex im Repository starten und den Projektkontext explizit laden:

```powershell
cd C:\TrafficJam
codex "Lies AGENTS.md und docs/DEVELOPMENT_SETUP.md vollständig. Prüfe danach git status und den aktuellen Repository-Stand. Fasse kurz zusammen, was vorhanden ist, und ändere noch nichts, bis ich dir die nächste konkrete Aufgabe gebe."
```

`AGENTS.md` wird von Codex im Repository automatisch als dauerhafte Projektanweisung erkannt.
Der zusätzliche Startprompt stellt sicher, dass auch Setup und aktueller Arbeitsstand geprüft
werden.
