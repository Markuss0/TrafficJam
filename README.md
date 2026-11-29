# Traffic Jam

**Eine native Android-App, die Menschen im selben Verkehrsumfeld verbindet.**
Traffic Jam zeigt aktive Nutzer in der Nähe auf einer Karte und ermöglicht Kontakt über
Nachrichtenanfragen, private Chats und automatisch erkannte Staugruppen. Fremde Positionen
werden nur ungefähr angezeigt. Texteingabe und Spiele sind in der App während erkannter Fahrt
gesperrt; Beifahrer können die Bedienung ausdrücklich freigeben.

Das Projekt ist ein **Entwicklungsprototyp** mit Android-Client und eigenem Backend. Es ist
noch keine fertig veröffentlichte App. Insbesondere die Datenschutzerklärung und die
Ende-zu-Ende-Prüfung von Firebase Push und Android Auto sind vor einer Veröffentlichung offen.

## Funktionen

- **Karte und Nearby:** Google-Maps-Karte, einstellbarer Umkreis, ungefähre Fahrerpositionen,
  Online-Status, Fahrtrichtungsfilter und dynamische Standortübertragung.
- **Konto und Profil:** Registrierung, Login, lokal verschlüsselte Sitzung, Profilbild,
  Fahrzeug, Bezirkskürzel, Statustext, Sichtbarkeit und Schalter für Nachrichtenanfragen.
- **Private Kommunikation:** Anfragen senden, annehmen oder ablehnen; persistente Chats mit
  Nachrichtenpagination, Ungelesen-Zählern, Sprachnachrichten und Echtzeitaktualisierung.
- **Staugruppen:** Serverseitige Erkennung langsamer Fahrergruppen, Darstellung auf der Karte,
  automatischer oder manueller Beitritt und Gruppenchat mit Text und Sprache.
- **Verkehrsmeldungen:** Meldungen zu Stau, Unfall, Gefahren und weiteren Ereignissen mit
  optionalem Foto; Bestätigungen „Noch da“/„Weg“ und zeitlicher Ablauf.
- **Mini-Spiele im privaten Chat:** Tic-Tac-Toe, Vier gewinnt, Schere–Stein–Papier und
  Kennzeichen-Duell; Regeln und Spielzustand werden serverseitig geprüft.
- **Benachrichtigungen:** Firebase Cloud Messaging für Chat- und weitere Ereignisse;
  Benachrichtigungstipp öffnet den passenden Bereich. MessagingStyle-Benachrichtigungen und
  Sprachantworten über Android Auto sind implementiert; die vollständige Integration muss noch
  am Gerät geprüft werden.
- **Nutzerkontrolle:** Blockieren, Entblocken, Missbrauch melden, Datenschutzzustimmung,
  Datenexport und Konto löschen.
- **Entwicklungswerkzeuge:** GPS-Simulation und ausdrücklich gekennzeichnete Testdaten für
  Nearby-Fahrer, Staugruppen und Verkehrsmeldungen.

## Screenshots

Im Repository liegen derzeit keine freigegebenen App-Screenshots vor. Aufnahmen von Karte,
Chat und Profil mit ausschließlich synthetischen Testdaten werden für die Projektdarstellung
noch benötigt.

## Tech-Stack

| Bereich | Technologien |
| --- | --- |
| Android | Kotlin, Jetpack Compose, Material 3, AndroidX Lifecycle, DataStore |
| Karte und Standort | Google Maps Compose, Android-Standortdienste, Foreground Service |
| Netzwerk | Retrofit mit Gson, REST/HTTP, Socket.IO |
| Backend | Node.js ≥ 22.9, TypeScript, nativer Node-HTTP-Server |
| Datenhaltung | PostgreSQL, PostGIS, versionierte SQL-Migrationen, `pg` |
| Push | Firebase Cloud Messaging, Firebase Admin SDK |
| Lokale Sitzung | AES-GCM mit Schlüssel im Android Keystore |
| Tests und Build | JUnit, Node-Test-Runner, TypeScript, Gradle Wrapper |

Der Android-Client unterstützt Android 7.0/API 24 und höher. Das Projekt kompiliert mit
Android SDK 37; die Gradle-Daemon-Konfiguration fordert JDK 25 an.

## Architektur

```mermaid
flowchart LR
    UI[Android: Compose-Oberfläche] --> Client[API-, Sitzungs- und Standortdienste]
    Client -->|REST| API[Node.js / TypeScript]
    API <-->|Socket.IO| Client
    API --> Services[Auth, Chat, Spiele, Staugruppen, Meldungen, Datenschutz]
    Services --> DB[(PostgreSQL / PostGIS)]
    Services --> Files[Lokaler Medien-Speicher]
    Services --> Push[Firebase Cloud Messaging]
    Push -->|Push-Benachrichtigungen| Client
```

Compose-Bildschirme verwenden die API-, Authentifizierungs-, Standort- und Echtzeitdienste des
Clients. Das Backend prüft Zugriff und Eingaben, verarbeitet Fachlogik und speichert den
Zustand. Ein interner Eventbus verteilt Änderungen an Socket.IO und den Push-Dienst.
Hintergrundjobs erkennen Staugruppen und entfernen veraltete Standorte und Medien.

```text
app/src/main/java/com/example/trafficjam/
├── model/       Datenmodelle für API und Oberfläche
├── service/     API, Auth, Standort, Push, Echtzeit, Spiele und Audio
└── ui/          Compose-Bildschirme und Theme
backend/
├── src/         HTTP-API und fachliche Dienste
└── migrations/  Versionierte PostgreSQL-/PostGIS-Migrationen
docs/            Einrichtung, Entwicklungsstände und Planung
```

## Lokal starten

Die vollständige Windows-Anleitung steht in
[docs/DEVELOPMENT_SETUP.md](docs/DEVELOPMENT_SETUP.md). Benötigt werden Git, Node.js ≥ 22.9,
PostgreSQL mit PostGIS, Android Studio mit SDK 37 sowie die von Gradle angeforderte JDK-25-JVM
(gegebenenfalls per Toolchain-Download).

### 1. Backend

Eine lokale Datenbank mit eigenem Benutzer anlegen und darin PostGIS aktivieren:

```sql
CREATE EXTENSION IF NOT EXISTS postgis;
```

Anschließend im Projektverzeichnis:

```powershell
cd backend
Copy-Item .env.example .env
npm.cmd ci
```

In `backend/.env` die eigenen Datenbankwerte setzen. Für ein Smartphone im selben privaten
Netzwerk außerdem `HOST=0.0.0.0` setzen und den Backend-Port erreichbar machen. Danach:

```powershell
npm.cmd run migrate:up
npm.cmd test
npm.cmd start
```

`GET http://localhost:3000/health` liefert bei laufendem Server `{"status":"ok"}`.
Details zu Datenbankmigrationen und Hosting stehen in [backend/README.md](backend/README.md).

### 2. Android

Im Projektstamm eine nicht versionierte `local.properties` mit SDK-Pfad, eigenem
`MAPS_API_KEY` und `API_BASE_URL` anlegen. Der Emulator erreicht das lokale Backend unter
`http://10.0.2.2:3000/`; auf einem echten Gerät wird die im Netzwerk erreichbare Adresse
des Entwicklungs-PCs benötigt. Die HTTP-Konfiguration ist für lokale Debug-Builds vorgesehen;
ein öffentliches Backend benötigt HTTPS.

```powershell
./gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

Die Debug-APK liegt anschließend unter `app/build/outputs/apk/debug/app-debug.apk`.
Die lokale App lässt sich ohne Firebase-Konfiguration bauen; echte Push-Benachrichtigungen
benötigen zusätzlich `app/google-services.json` und eine Backend-Konfiguration mit
`FIREBASE_PROJECT_ID` und `GOOGLE_APPLICATION_CREDENTIALS`. Die Service-Account-Datei wird
außerhalb des Repositorys gespeichert. Einrichtung und Zwei-Geräte-Test sind in der
[Entwicklungsanleitung](docs/DEVELOPMENT_SETUP.md) beschrieben.

## Datenschutz und Sicherheit

Das Backend speichert den aktuellen Fahrerstandort statt eines Bewegungsverlaufs. Veraltete
Standorte werden nach 15 Minuten durch einen Hintergrundjob gelöscht; bei Unsichtbarkeit und
Abmelden wird die Position entfernt. Nearby-Antworten enthalten gerundete Koordinaten und
Entfernungen. Verkehrsmeldungen und Staugruppen verwenden ebenfalls grobe Positionen.

Passwörter werden mit Scrypt und individuellem Salt gespeichert, Sitzungstokens serverseitig
als SHA-256-Hash. Die App verschlüsselt ihr lokal gespeichertes Zugriffstoken. Chatnachrichten
werden im Backend gespeichert; eine Ende-zu-Ende-Verschlüsselung ist nicht implementiert.
Meldungsfotos werden ohne EXIF-/GPS-Metadaten abgelegt. Die Fahrtsperre wird in der Android-App
über `ChatInputPolicy` umgesetzt und ist keine serverseitige Sicherheitsgrenze.

Lokale Konfigurationen, Zugangsdaten, Firebase-Service-Accounts, Datenexporte und hochgeladene
Medien gehören nicht in Git. Beispielwerte durch eigene lokale Werte ersetzen und für
öffentliche Demo-Aufnahmen ausschließlich synthetische Daten verwenden.

## Entwicklungsstand und nächste Schritte

Die Kernfunktionen einschließlich Staugruppen, Verkehrsmeldungen und Datenschutzwerkzeugen
sind implementiert. Vor einer Veröffentlichung bleiben unter anderem Betreiberangaben und
Datenschutzerklärung, E-Mail-Bestätigung und Passwortzurücksetzung sowie vollständige
Gerätetests von Push und Android Auto zu erledigen. Detaillierte Entwicklungsnotizen stehen
in [docs/](docs/); sie dokumentieren den jeweiligen Arbeitsstand und ersetzen keine aktuelle
Build- oder Testprüfung.

Die Schriftarten Overpass und Overpass Mono werden mit ihrer
[SIL Open Font License](docs/licenses/Overpass-OFL.txt) mitgeliefert.
