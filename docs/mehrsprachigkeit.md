# Mehrsprachigkeit – Stand 29.10.2026 (unterbrochen, WIP)

Sprachen: Deutsch (Basis), Englisch, Italienisch, Ungarisch, Slowenisch, Kroatisch, Tschechisch,
Polnisch, Türkisch, seit 1.11. auch Französisch, Spanisch, Niederländisch, Rumänisch und Portugiesisch
(14 Sprachen). **Alle Übersetzungen außer Deutsch sind maschinell – bitte von Muttersprachlern
prüfen lassen.**

## So funktioniert es

- Texte stehen in `tools/i18n/strings/*.cjs` (pro App-Bereich eine Datei, die ersten 9 Sprachen pro Text).
- Die später dazugekommenen Sprachen stehen je in einer Datei `tools/i18n/translations/<code>.cjs`
  (Schlüssel → Text). Neue Texte müssen auch dort ergänzt werden, sonst bricht der Generator ab.
- `node tools/i18n/generate.cjs` erzeugt daraus `app/src/main/res/values*/strings.xml`
  (bricht ab, wenn eine Übersetzung fehlt). Die XML-Dateien nicht von Hand ändern.
- App-Sprache: Tab „Ich“ → „Sprache“ (Android 13+ über die Android-App-Sprache, erscheint auch in den
  Systemeinstellungen; `res/xml/locales_config.xml`). Ältere Android-Versionen folgen der Systemsprache.
- „Ich spreche“: Profilfeld `spoken_languages` (Migration 000021), bis 6 Codes, im Fahrer-Fenster.

## Stand 30.10.2026: fertig

Alle App-Bildschirme nutzen Text-Ressourcen in 9 Sprachen (444 Texte): Anmeldung, Karte, Fahrer-Fenster,
Meldungen und Sprach-Meldung, Chats, Spiele, Stau-Gruppen, Funk, Profil inkl. Sprache/„Ich spreche“,
Datenschutz, Admin-Ansicht, Strike-Hinweise, Fahrt-Benachrichtigung. Entfernungen nutzen das
Dezimalzeichen der App-Sprache. Am Handy über die App-Sprache Englisch geprüft (danach wieder
„Wie am Handy“).

## Bewusst noch deutsch

- Die ausführliche Datenschutzerklärung (Entwurf, rechtlich ungeprüft); in anderen Sprachen steht ein
  Hinweis davor.
- Push-Benachrichtigungen und Android Auto (`service/push`, `car/`) – werden abgeschaltet
  (kein Firebase, nur Handy).
- Debug-Werkzeuge (GPS-Test).
- Länder-Antworten im Kennzeichen-Duell (kommen als Text vom Server).

## Server-Texte (30.10.)

Systemnachrichten (Stau-Gruppe beigetreten/verlassen/automatisch hinzugefügt, Verkehrsmeldung in der
Gruppe, Spielergebnis) speichert der Server mit `system_code` + `system_args` (Migration 000022).
Die App baut daraus den Satz in ihrer Sprache (`ui/chat/SystemMessages.kt`); `body` bleibt deutsch
für ältere Apps und alte Nachrichten.
