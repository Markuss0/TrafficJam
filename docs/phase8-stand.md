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

- Am Handy: Simulierte Stau-Gruppen-Nachricht erscheint als Konversation („TEST Stau A2 Graz – Test-Stau 1: …“),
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
4. **Desktop Head Unit (DHU)** zum Testen am PC: liegt in `tools/desktop-head-unit` (DHU 2.1, 7 MB,
   von dl.google.com, SHA-1 geprüft, in `.gitignore`). Am Handy in Android Auto ⋮ →
   **„Server für Infotainmentsystem starten“** (so heißt der Eintrag auf Georges Samsung), dann am PC
   `TrafficJam Auto-Simulator starten.bat`. Die DHU verbindet sich nicht neu, wenn der Server erst
   danach gestartet wird – dann die Batch-Datei neu starten.

## DHU-Test (28.10.) – bestanden

- Android Auto zeigt die Chat-Nachricht von Lena als Konversation („Lena Stau – Zum Vorlesen tippen“)
  mit Vorlesen und Antworten.
- **Sprachantwort Ende-zu-Ende**: Antwort per Sprache in der DHU → `MessageActionReceiver` → REST →
  Nachricht von Fahrer-2006 im Test-Chat gespeichert (12:08:07), sofort danach als gelesen markiert
  (`conversation_reads` 12:08:07.904), Lena hat automatisch geantwortet. Die Benachrichtigung am Handy
  verschwindet danach (Android Auto löst nach der Antwort „Als gelesen markieren“ aus).
- Achtung: Die DHU nimmt das **echte PC-Mikrofon**; zuerst wurde ein im Raum gesagtes „ja“ gesendet.
  Für gezielte Tests `mic play <wav>` in der DHU-Konsole (Testsatz mit der Windows-Stimme „Hedda“
  erzeugt, wurde korrekt erkannt).
- Stau-Gruppe: „TEST Stau A2 Graz“ erscheint als eigene Konversation mit Vorlesen, Antworten und
  Stummschalten; Sprachnachrichten werden als Text-Hinweis angesagt.
- Test-Chat in der lokalen DB: Fahrer-2006 ↔ Lena Stau (`955cd874-8f2e-41f7-9ad9-c15d23ff991a`).
  Simulieren:
  `adb shell "am broadcast -a com.example.trafficjam.DEBUG_PUSH -p com.example.trafficjam --es type new_message --es conversationId 955cd874-8f2e-41f7-9ad9-c15d23ff991a --es senderUserId a60f39bd-7bd1-471c-adae-5a968a616427 --es senderUsername 'Lena Stau' --es kind text --es body 'TEST: Hallo'"`
- DHU-Konsole: `tap x y`, `mic begin`, `mic play <wav>`, `screenshot <Datei>`, `quit`.

## Tipp-Sperre für Antworten in der Handy-Benachrichtigung (28.10.)

- `ChatInputPolicy.canReplyFromNotification`: Antwort erlaubt, wenn Android Auto verbunden ist
  (Sprachantwort) oder wenn die normale Tipp-Regel es erlaubt (Stand oder „Ich bin Beifahrer“).
- `AndroidAutoConnection` liest `content://androidx.car.app.connection` (derselbe Weg wie
  CarConnection aus der Car App Library, ohne zusätzliche Bibliothek; `<queries>` im Manifest).
  Am Handy geprüft: mit verbundenem Simulator liefert er `CarConnectionState=2`.
- Gesperrt → die Nachricht wird **nicht** gesendet, in der Benachrichtigung erscheint der Hinweis
  „Nicht gesendet: Während der Fahrt nur im Stand oder per Sprache im Auto antworten.“
- Unit-Test grün, Build grün, APK installiert.
- **Noch offen:** Nach der Änderung die Sprachantwort im Simulator nochmals prüfen (der Versuch am
  28.10. ging daneben, siehe unten) und den gesperrten Fall am Handy mit GPS-Test (Fahrt simulieren)
  ausprobieren.
- **Vorfall beim Test:** Der Testsatz „… ich stehe auch im Stau“ landete nicht in Traffic Jam,
  sondern bei Google Maps als Staumeldung von Georges Konto (sofort „Rückgängig“ getippt, Wirkung
  unklar; George informiert). Darum: Testsätze ohne Verkehrs-Begriffe verwenden (`antwort2.wav`:
  „Bin gleich da“) und „Antworten“ sofort antippen, solange die Nachricht noch angezeigt wird;
  sonst geht `mic play` an den allgemeinen Assistenten.

## Car App Library (Kategorie POI) – Bewertung, nicht gebaut

- POI-Apps sind laut Google für Orte gedacht, die man ansteuert (Parken, Laden, Tanken u. ä.).
  Gefahren- und Verkehrsmeldungen gehören zu Navigations-Apps (wie Waze); Stau-Gruppen sind Chats,
  für die nur Benachrichtigungen erlaubt sind.
- Einschätzung: Eine Karte mit Meldungen/Stau-Gruppen im Auto würde bei der Play-Prüfung sehr
  wahrscheinlich abgelehnt. Empfehlung: nicht bauen; Meldungen bleiben auf dem Handy und als Hinweis.

## Offen

- Erledigt: Tipp-Antwort am Handy während der Fahrt gesperrt (siehe oben); Simulator-Nachtest offen.
- Ende-zu-Ende-Test mit Firebase und DHU bzw. im Auto.
- Aus Phase 7 noch offen: E-Mail-Bestätigung und Passwort zurücksetzen (Roadmap-Ergänzung, vor
  Phase 9 nötig); braucht einen E-Mail-Anbieter.
