# Umbau nach Georges Entwurf – Stand

Stand: 24.10.2026

## Prüfstatus

- Backend: `npm.cmd test` → 76 grün, 2 rot. Die 2 roten Tests („rejects short passwords“,
  „auth rate limit“) scheitern wegen der bewusst gelockerten `TEST:`-Regeln in `app.ts` und sind
  schon vor dem Umbau rot gewesen.
- Migrationen 000012 und 000013 sind auf der lokalen DB angewendet.
- Android: `./gradlew.bat testDebugUnitTest assembleDebug` grün, APK unter
  `app/build/outputs/apk/debug/app-debug.apk`.
- Am 24.10. auf dem Galaxy S21+ installiert: Karte, Chats-Tab und Profil sehen wie im Entwurf aus.

## Erledigt

Backend
- Profilfelder `car`, `plate_district`, `status_text`, Schalter `chat_requests_enabled`
  (Anfragen werden abgelehnt, wenn aus), Radius 250 m bis 50 km.
- Spitzname (Migration 000019, `profiles.nickname`): freiwillig, 2–20 Zeichen, Steuerzeichen
  entfernt und Leerzeichen zusammengefasst, leer = löschen, nicht eindeutig (Fahrer werden über
  die User-ID erkannt). Der Server zeigt anderen überall `COALESCE(nickname, username)`
  (Nearby-Fahrer, Chats, Anfragen, Stau-Gruppen, Meldungen, Spiele, Push/Socket-Namen).
  `/me` liefert `nickname` und `displayName`. Auto, Bezirk, Status und Spitzname sind alle
  freiwillig; leere Felder blendet das Fahrer-Sheet aus. Im Profil zeigt „Mein Auto“ das Feld
  „Spitzname“ und den Hinweis, dass alles freiwillig ist.
- Nearby-Fahrer liefern Auto/Bezirk/Status, `online` (90 s) und bleiben 10 min als „offline“ sichtbar.
- Neue Spiele `rock_paper_scissors` (verdeckt, wer zuerst 3 Punkte hat) und `plate_duel`
  (6 Fragen, 4 Antworten), Logik in `backend/src/games/rounds.ts`.
- Spielergebnis als Systemnachricht (`messages.kind = 'system'`, ohne Push).
- Ungelesen-Zähler pro Chat (`conversation_reads`, `POST /conversations/:id/read`).

Android
- Overpass/Overpass Mono (res/font), Entwurfsfarben hell/dunkel (`ui/theme`).
- Untere Tab-Leiste Karte / Chats (Badge) / Ich (`ui/MainShell.kt`).
- Karte: Kopfleiste, Filter-Chips, Banner „Freie Fahrt“, Umkreis-Karte mit Slider 1–50 km,
  „Auf mich zentrieren“, gestrichelter Umkreis mit km-Label, Fahrer-Marker (Farbe, Initialen,
  Online-Punkt, Chat-Ring, Ungelesen-Zähler), eigener Punkt mit pulsierendem Halo.
- Fahrer-Bottom-Sheet mit Kacheln Auto/Bezirk/Status, Statuszeile und Aktionen je Zustand.
- Chats-Tab mit Anfragen (Annehmen/Ablehnen), Chats (Ungelesen-Badge), gesendeten Anfragen.
- Chat: neuer Kopf mit „Spiel“, Blasen, Systemmeldungen, Einladungskarte „Mitspielen“,
  Fahrsperre-Balken, Spiel-Auswahl als Sheet, Vollbild-Spielfeld mit Punktestand und Revanche.
- Profil „Ich“: Auto/Bezirk/Status bearbeiten, Sichtbarkeit, Chat-Anfragen, Segment
  „Ich fahre / Beifahrer“, blockierte Nutzer, Abmelden.

## Offen

- Mit zweitem Gerät testen: Fahrer-Marker, Sheet, Anfragen, Spiele zu zweit; danach Feinschliff.
- Kennzeichen-Duell: Österreich (50 %) plus Nachbarländer und Länderkennzeichen (`backend/src/games/plates.ts`).
- Stau-Gruppen (Phase 5): siehe docs/phase5-stand.md. Später:
  Sprachnachrichten während der Fahrt.

## Nächster Schritt

Backend starten (`cd backend`, `npm.cmd start`, HOST=0.0.0.0), Handy per USB anstecken,
`adb install -r app/build/outputs/apk/debug/app-debug.apk`, Screenshots prüfen.
