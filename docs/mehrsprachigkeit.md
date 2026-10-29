# Mehrsprachigkeit – Stand 29.10.2026 (unterbrochen, WIP)

Sprachen: Deutsch (Basis), Englisch, Italienisch, Ungarisch, Slowenisch, Kroatisch, Tschechisch,
Polnisch, Türkisch. **Alle Übersetzungen außer Deutsch sind maschinell – bitte von Muttersprachlern
prüfen lassen.**

## So funktioniert es

- Texte stehen in `tools/i18n/strings/*.cjs` (pro App-Bereich eine Datei, alle 9 Sprachen pro Text).
- `node tools/i18n/generate.cjs` erzeugt daraus `app/src/main/res/values*/strings.xml`
  (bricht ab, wenn eine Übersetzung fehlt). Die XML-Dateien nicht von Hand ändern.
- App-Sprache: Tab „Ich“ → „Sprache“ (Android 13+ über die Android-App-Sprache, erscheint auch in den
  Systemeinstellungen; `res/xml/locales_config.xml`). Ältere Android-Versionen folgen der Systemsprache.
- „Ich spreche“: Profilfeld `spoken_languages` (Migration 000021), bis 6 Codes, im Fahrer-Fenster.

## Fertig übersetzt (Code nutzt `stringResource`/`getString`)

- Anmeldung/Registrierung, Sitzungsprüfung (`ui/auth`, `TrafficJamApp.kt`)
- Karte, Filter, Umkreis, Fahrer-Fenster (`ui/map`)
- Meldungen inkl. Typen, Stecknadel, Detail, Sprach-Meldung (`ui/report`, `TrafficReportType.labelRes`)
- Chats, Chat, Blockieren/Melden-Dialoge, Mini-Spiele inkl. Kennzeichen-Duell (`ui/chat`)
- Sprache/„Ich spreche“ (`ui/profile/LanguageSection.kt`)

## Hier geht es weiter (noch deutsch im Code)

1. `tools/i18n/strings/60-jam-radio.cjs` ist **schon geschrieben und erzeugt**, aber der Code nutzt
   die Texte noch nicht: `ui/jam/JamChatScreen.kt`, `ui/jam/JamUi.kt` (Stau-Name aus dem Geocoder,
   `jamStats`, `jamClosingNote` – Test `JamClosingNoteTest` anpassen), `ui/radio/RadioUi.kt`,
   `model/radio/RadioModels.kt` (`radioChannelLabel`), `ui/components/Voice.kt`, `ui/MainShell.kt`
   (Tab-Leiste, Snackbars).
2. `ui/components/Components.kt` `formatDistance`: Dezimaltrennzeichen nach Sprache (Test
   `RoundGameRulesTest` erwartet „1,2 km“ → mit `Locale.GERMAN` aufrufen).
3. Noch offen: `ui/profile/ProfileScreen.kt`, `ui/privacy/PrivacyScreens.kt`,
   `ui/moderation/*` (Admin-Ansicht, Strike-Hinweise), Benachrichtigungen (`service/push`).
4. Server: Systemnachrichten in Stau-Gruppen und Spiel-Ergebnisse sind noch deutsche Texte;
   Fehler sollten als Codes kommen und die App übersetzt sie.
5. Danach: Am Handy über die App-Sprachwahl Englisch testen (Systemsprache nicht ändern).
