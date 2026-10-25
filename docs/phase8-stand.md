# Phase 8 – Android Auto (Stand 25.10.)

Google erlaubt Chat-Apps im Auto keine eigene Oberfläche und keine Spiele. Nachrichten erscheinen
dort nur als Benachrichtigung, werden vorgelesen und lassen sich per Sprache beantworten.

## Umgesetzt

- **Push nur noch als Daten** (`backend/src/push/push-notification-service.ts`, `buildPushMessage`):
  ohne `notification`-Block. Dadurch baut die App jede Benachrichtigung selbst, auch im Hintergrund –
  Voraussetzung für Android Auto.
- **Neue Pushes**: Nachrichten in Stau-Gruppen (`jam_message`, nicht an den Absender) und neue
  Verkehrsmeldungen in der Nähe (`traffic_report`, nur Typ und Text, kein Foto, nicht an den Melder;
  Empfänger wie beim Karten-Update: aktive Fahrer im eigenen Radius, ohne Blockierte).
- **Sprachnachrichten** werden als Text angekündigt: „🎤 Sprachnachricht von Lena – am Handy anhören“.
- **App** (`service/push/`):
  - `PushPayload` liest die Push-Daten (testbar ohne Android).
  - `MessageNotifications` baut für private Chats und Stau-Gruppen eine `MessagingStyle`-Benachrichtigung
    (Absender als `Person`, Gruppenname als Konversationstitel, eine Benachrichtigung pro Chat/Gruppe,
    neue Nachrichten werden angehängt) mit
    „Antworten“ (`RemoteInput`, `SEMANTIC_ACTION_REPLY`, `showsUserInterface=false`) und unsichtbarem
    „Als gelesen markieren“ (`SEMANTIC_ACTION_MARK_AS_READ`).
  - `MessageActionReceiver` sendet die Antwort über die bestehende REST-API, markiert als gelesen und
    hängt die eigene Antwort („Du“) an die Benachrichtigung an. Funktioniert auch, wenn die App zu ist.
  - Anfragen, Annahmen, Spieleinladungen, „Du stehst im Stau“ und Verkehrsmeldungen: einfache
    Benachrichtigung im Kanal „Hinweise“; Antippen öffnet die App (Annehmen/Ablehnen nur am Handy).
    Android Auto zeigt diese bewusst nicht an (nur Nachrichten).
- `res/xml/automotive_app_desc.xml` mit `<uses name="notification"/>` und Metadaten
  `com.google.android.gms.car.application` im Manifest.
- **Nur Debug-Build**: `DebugPushReceiver` simuliert Pushes ohne Firebase:

```powershell
adb shell "am broadcast -a com.example.trafficjam.DEBUG_PUSH -p com.example.trafficjam --es type new_message --es conversationId <id> --es senderUserId <id> --es senderUsername Lena --es kind text --es body Hallo"
```

## Am Handy geprüft

- Simulierte Stau-Gruppen-Nachricht erscheint als Konversation („TEST Stau A2 Graz – Test-Stau 1: …“),
  die Verkehrsmeldung als kurzer Hinweis. Antworten konnte nicht gegen einen echten Chat getestet
  werden (in der Datenbank gab es gerade keinen privaten Chat).
- Echte Pushes kommen lokal noch nicht an: Firebase ist auf diesem PC nicht eingerichtet
  (`app/google-services.json` und `FIREBASE_PROJECT_ID` fehlen).

## Was George einstellen muss

1. **Firebase** (für echte Pushes): `google-services.json` nach `app/`, im Backend `.env`
   `FIREBASE_PROJECT_ID` und `GOOGLE_APPLICATION_CREDENTIALS` (Datei außerhalb des Repos).
2. **Android Auto am Handy**: Einstellungen → Android Auto → ganz unten 10× auf „Version“ tippen →
   Entwicklermodus. Im Menü (⋮) → Entwicklereinstellungen → **„Unbekannte Quellen“** aktivieren
   (sonst blendet Android Auto Benachrichtigungen von Apps aus, die nicht aus dem Play Store kommen).
3. Benachrichtigungen für Traffic Jam erlauben (ist an).
4. **Desktop Head Unit (DHU)** zum Testen am PC: im SDK Manager „Android Auto Desktop Head Unit
   Emulator“ installieren (fehlt noch). Dann am Handy in den Android-Auto-Entwicklereinstellungen
   „Server für Haupteinheit starten“, am PC `adb forward tcp:5277 tcp:5277` und
   `%LOCALAPPDATA%\Android\Sdk\extras\google\auto\desktop-head-unit.exe`.

## DHU-Test (25.10., unterbrochen – George macht Pause)

- DHU 2.1 (Windows, 7 MB, von dl.google.com, SHA-1 geprüft) liegt in `tools/desktop-head-unit`
  (in `.gitignore`). Start: `TrafficJam Auto-Simulator starten.bat` im Projektordner.
- Die DHU verbindet sich per `adb forward tcp:5277` („connected“), das Fenster bleibt aber bei
  **„Waiting for phone…“**. Wahrscheinlich läuft „Server für Haupteinheit starten“ in Android Auto am
  Handy noch nicht wirklich, oder Android Auto will beim ersten Verbinden am Handy etwas bestätigen.
  Nächster Schritt: Am Handy Android Auto öffnen, prüfen, ob der Server läuft (⋮ → „Server für
  Haupteinheit starten“ bzw. „beenden“ steht dort), Hinweise am Handy bestätigen, dann Batch-Datei neu starten.
- Für den Antwort-Test gibt es in der lokalen Datenbank einen Test-Chat Fahrer-2006 ↔ Lena Stau
  (`955cd874-8f2e-41f7-9ad9-c15d23ff991a`) mit einer Nachricht „TEST: Steht ihr auch seit 10 Minuten?“.
  Simulieren:
  `adb shell "am broadcast -a com.example.trafficjam.DEBUG_PUSH -p com.example.trafficjam --es type new_message --es conversationId 955cd874-8f2e-41f7-9ad9-c15d23ff991a --es senderUserId a60f39bd-7bd1-471c-adae-5a968a616427 --es senderUsername 'Lena Stau' --es kind text --es body 'TEST: Steht ihr auch seit 10 Minuten?'"`
- In der DHU-Konsole: `mic begin` (Sprachantwort), `screenshot <Datei>` (nur mit Bild), `quit`.

## Car App Library (Kategorie POI) – Bewertung, nicht gebaut

- POI-Apps sind laut Google für Orte gedacht, die man ansteuert (Parken, Laden, Tanken u. ä.).
  Gefahren- und Verkehrsmeldungen gehören zu Navigations-Apps (wie Waze); Stau-Gruppen sind Chats,
  für die nur Benachrichtigungen erlaubt sind.
- Einschätzung: Eine Karte mit Meldungen/Stau-Gruppen im Auto würde bei der Play-Prüfung sehr
  wahrscheinlich abgelehnt. Empfehlung: nicht bauen; Meldungen bleiben auf dem Handy und als Hinweis.

## Offen

- Inline-Antwort in der Benachrichtigung am **Handy** ist Tippen – auch während der Fahrt. Im Auto
  wird per Sprache geantwortet. Später prüfen, ob die Antwort am Handy während der Fahrt gesperrt
  werden soll (Erkennung „mit Android Auto verbunden“ bräuchte die Car-App-Library).
- Ende-zu-Ende-Test mit Firebase und DHU bzw. im Auto.
- Aus Phase 7 noch offen: E-Mail-Bestätigung und Passwort zurücksetzen (Roadmap-Ergänzung, vor
  Phase 9 nötig); braucht einen E-Mail-Anbieter.
