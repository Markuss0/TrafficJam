from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor, white
from reportlab.lib.styles import ParagraphStyle
from reportlab.platypus import Paragraph
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from pypdf import PdfReader
from pathlib import Path

root=Path('C:/Projekte/TrafficJam')
out=root/'output/pdf/TrafficJam_ToDo_bis_zur_Veroeffentlichung.pdf'
pdfmetrics.registerFont(TTFont('Arial','C:/Windows/Fonts/arial.ttf'))
pdfmetrics.registerFont(TTFont('ArialB','C:/Windows/Fonts/arialbd.ttf'))
c=canvas.Canvas(str(out),pagesize=(595.28,841.89))
c.setTitle('Traffic Jam - To-do bis zur Veröffentlichung')
c.setAuthor('Traffic Jam Projektplanung')
navy=HexColor('#17283F'); blue=HexColor('#2169C6'); muted=HexColor('#58687B')
sty=ParagraphStyle('body',fontName='Arial',fontSize=10,leading=14,textColor=navy)
small=ParagraphStyle('small',parent=sty,fontSize=9,leading=12,textColor=muted)
bold=ParagraphStyle('bold',parent=sty,fontName='ArialB',fontSize=11,leading=15)
y=0
def para(text,style=sty,x=48,width=499):
 global y
 p=Paragraph(text,style); w,h=p.wrap(width,800); p.drawOn(c,x,y-h); y-=h+7
def page(n,title,sub):
 global y
 c.setFillColor(navy); c.rect(0,757,596,85,fill=1,stroke=0)
 c.setFillColor(HexColor('#9CC8FF')); c.setFont('ArialB',9); c.drawString(48,812,'TRAFFIC JAM  /  RELEASE-CHECKLISTE')
 c.setFillColor(white); c.setFont('ArialB',21); c.drawString(48,780,title)
 y=735; para(sub,small)
 c.setStrokeColor(HexColor('#DCE3EC')); c.line(48,44,547,44)
 c.setFont('Arial',8); c.setFillColor(muted)
 c.drawString(48,29,'Stand: 26.10.2026 | Arbeitsplan, keine Freigabe des aktuellen Builds')
 c.drawRightString(547,29,f'{n} / 5')
def task(code,title,status,action,accept):
 global y
 y-=6
 c.setStrokeColor(blue); c.rect(48,y-12,10,10,fill=0,stroke=1)
 para(f'{code}  {title}',bold,x=68,width=479)
 para(f'<b>{status}</b> | {action}',sty,x=68,width=479)
 para(f'<b>Erledigt, wenn:</b> {accept}',small,x=68,width=479)
 y-=4
def end():
 if y<58: raise RuntimeError(f'Page overflow: {y}')
 c.showPage()
page(1,'Was heißt „fertig“?','Zielannahme: eine stabile Android-Version 1.0 für externe Nutzer mit dauerhaft erreichbarem Backend.')
para('Die wesentlichen Funktionen der HTML-Demo sind bereits umgesetzt. Der Schwerpunkt liegt jetzt auf zuverlässigem Betrieb, fehlenden Kontoabläufen, Sicherheit und nachgewiesener Qualität.')
para('Bereits vorhanden',bold)
para('Google Maps und Nearby-Fahrer, Radius und Filter, Profile, Anfragen, private Chats, Stau-Gruppen, Sprachnachrichten, vier Mini-Spiele, Verkehrsmeldungen mit Fotos, Blockieren/Melden sowie Datenexport und Kontolöschung. Android-Auto-Nachrichten sind vorbereitet.')
para('So ist die Liste zu lesen',bold)
para('<b>P0:</b> vor einer externen Beta klären bzw. erledigen.<br/><b>P1:</b> vor der öffentlichen Version 1.0 abschließen.<br/><b>P2:</b> spätere Verbesserung; nur bei belegtem Bedarf vorziehen.')
para('<b>Offen</b> = im Code oder Projektbericht als fehlend erkennbar.<br/><b>Prüfen</b> = vorhanden, aber aktuelle Abnahme fehlt.<br/><b>Einrichten</b> = Betriebs- oder Veröffentlichungsschritt, dessen Abschluss nicht belegt ist.')
task('P0-01','Einen reproduzierbaren Teststand herstellen','Prüfen','Aktuelle APK und Backend aus demselben Stand bauen. Lokale Änderungen an Abhängigkeiten prüfen. Testregeln bei der Registrierung für normale Tests deaktivieren.','Backend-Tests, Android-Unit-Tests und Debug-Build laufen fehlerfrei; Commit, Konfiguration und Ergebnisse sind notiert.')
task('P0-02','Verbindung und Datenbank stabilisieren','Prüfen','PC-IP/API_BASE_URL, HOST, Firewall und Maps-Freigabe prüfen. PostGIS und alle Migrationen auf einer Testdatenbank kontrollieren.','Zwei Geräte erreichen den Server; Karte, Login und Standort funktionieren auch nach einem Neustart.')
para('Hinweis zur Aussagekraft',bold)
para('Grundlage sind der gelesene Code, der HTML-Vergleich und die Projektberichte vom 24./25.10.2026. Für diese PDF wurden keine neuen Builds, Tests oder Live-Prüfungen durchgeführt. Frühere rote Tests sind historische Befunde, kein bestätigter aktueller Fehler.',small)
end()
page(2,'P0 - Konto und Schutz','Diese Punkte sind vor einem Test mit externen Nutzern abzuarbeiten.')
task('P0-03','E-Mail-Bestätigung und Passwort-Reset','Offen','E-Mail-Versand anbinden; Bestätigungs- und Resetabläufe in Backend und App ergänzen. Token zeitlich begrenzen und nur einmal zulassen.','Registrierung, Bestätigung und Reset funktionieren; abgelaufene/benutzte Links werden abgewiesen; Versand und Fehlversuche sind begrenzt.')
task('P0-04','Datenschutztext und Betreiberangaben','Offen','Platzhalter für Betreiber, Kontakt und Hosting ersetzen. Tatsächliche Datenflüsse, Dienste und Löschfristen dokumentieren und fachlich/rechtlich prüfen lassen. Passwortspeicherung korrekt als Hashing beschreiben.','Kein Entwurf und keine Platzhalter mehr sichtbar; Angaben stimmen mit der Umsetzung überein; öffentliche Informationsseite ist verfügbar.')
task('P0-05','Datenschutz auch serverseitig durchsetzen','Offen / prüfen','Die derzeit nur in der App erzwungene Zustimmung für relevante API-Zugriffe absichern. Verhalten bei neuer Textversion und Widerruf festlegen; Testskripte davon trennen.','Direkte API-Aufrufe können die vorgesehene Freigabe nicht umgehen; ohne Freigabe werden keine dafür gesperrten Standortdaten angenommen.')
task('P0-06','Fahrsperre an allen Eingabestellen prüfen','Prüfen','Chat, Spiele, Verkehrsmeldungen und Antworten aus Benachrichtigungen prüfen. Verhalten bei GPS-Ausfall oder altem Bewegungssignal festlegen; Freigabe nach 30 Sekunden ohne Signal kritisch testen.','Es gibt keine unbeabsichtigte Texteingabe während erkannter Fahrt; Beifahrermodus und sichere Fehlersituationen sind dokumentiert.')
task('P0-07','Zugriffe, Missbrauch und Testmodus absichern','Prüfen','REST und Socket.IO mit fremden IDs testen: Chats, Gruppen, Audio, Fotos, Export und Spiele. Blockierungen, Limits und Upload-Grenzen prüfen. Testlockerungen und Debug-Hilfen aus dem Livebetrieb ausschließen.','Fremde Daten bleiben unzugänglich; blockierte Nutzer können Sperren nicht umgehen; produktiver Start mit gelockerten Testregeln wird verhindert.')
task('P0-08','Meldungen tatsächlich bearbeiten können','Einrichten','Verantwortliche Person und einfachen geschützten Ablauf für Nutzermeldungen festlegen: prüfen, Inhalt entfernen, Nutzer sperren und Entscheidung nachvollziehen.','Eine Testmeldung wird von Eingang bis Maßnahme bearbeitet; Supportkontakt und Zuständigkeit sind festgelegt.')
end()
page(3,'P0/P1 - Echte Geräte und Daten','Vorhandene Funktionen systematisch abnehmen. Tests mit Testkonten und ohne Ablenkung eines Fahrers durchführen.')
task('P0-09','Firebase und echte Push-Zustellung','Einrichten / prüfen','Firebase-Konfiguration für App und Backend vervollständigen; Tokenregistrierung, Anfragen, Annahmen, Privat-/Gruppennachrichten und Zielbildschirm testen.','Nachrichten kommen bei offener und im Hintergrund befindlicher App sowie nach normalem Prozessende an; keine fremden oder doppelten Benachrichtigungen.')
task('P1-01','Chats und Spiele auf zwei Geräten','Prüfen','Annehmen/Ablehnen, Nachrichtenverlauf, ungelesene Zähler, Blockieren/Entblocken und alle vier Spiele testen. Gleichzeitige Aktionen und Wiederverbindung einbeziehen.','Beide Geräte zeigen denselben Zustand; keine verlorenen/duplizierten Nachrichten und keine unerlaubten oder doppelten Spielzüge.')
task('P1-02','Sprachnachrichten und Verkehrsmeldungen','Prüfen','Aufnahme/Wiedergabe in Privat- und Gruppenchat, Mikrofonablehnung, Upload-Abbruch sowie Fotoaufnahme, Galerie, Abstimmungen und Ablauf testen.','Audio lässt sich auf dem zweiten Gerät abspielen; Fotos enthalten keine unerwünschten Metadaten; Fehler sind verständlich und wiederholbare Aktionen funktionieren.')
task('P1-03','Standort und Stauerkennung im Praxistest','Prüfen','Mindestens drei Geräte oder kontrollierte Simulationen nutzen. Ampel, Parkplatz, Gegenverkehr, Parallelstraße, Brücke und GPS-Sprung prüfen; Gruppenbeitritt, Verlassen und Auflösung testen.','Erkennung und Gruppenwechsel sind nachvollziehbar; Fehlalarme sind erfasst und akzeptable Grenzen festgelegt. Keine exakten fremden Positionen werden offengelegt.')
task('P1-04','Export, Kontolöschung und Aufräumen','Prüfen','Mit einem Testkonto Daten exportieren und anschließend löschen. Datenbank, Sprach-/Fotodateien, Geräte-Token, Sitzungen und Realtime-Verbindungen kontrollieren; zeitgesteuerte Löschungen prüfen.','Export ist vollständig und nur dem Nutzer zugänglich; Löschung und Fristen wirken nachweislich. Verhalten bereits vorhandener Backups ist festgelegt.')
task('P1-05','Netzausfälle, Berechtigungen und Bedienung','Prüfen','WLAN/Mobilfunk-Wechsel, Serverausfall, App-Neustart, verweigerte Berechtigungen und Energiesparmodus testen. Kleine Displays, große Schrift, Hell/Dunkel und TalkBack prüfen.','Keine Sackgassen oder endlosen Ladeanzeigen; verständliche Wiederholung möglich; Kernbedienung bleibt lesbar und zugänglich.')
end()
page(4,'P1 - Betrieb und Veröffentlichung','Die folgenden Aufgaben machen aus dem lokalen Projekt einen dauerhaft nutzbaren Dienst.')
task('P1-06','Produktionsbackend mit HTTPS bereitstellen','Einrichten','Hosting, Domain, HTTPS und Socket.IO-Verbindung einrichten. Datenbank und Uploads dauerhaft speichern; Secrets getrennt verwalten; Dienst automatisch starten.','Release-App funktioniert über Mobilfunk ohne laufenden Entwickler-PC; Neustart verliert keine Daten; Test- und Liveumgebung sind getrennt.')
task('P1-07','Backups, Überwachung und Belastungstest','Einrichten / prüfen','Datenbank und Mediendateien sichern; Wiederherstellung proben. Fehler/Erreichbarkeit überwachen, Logs datensparsam halten. Erwartete Nutzerzahl festlegen und Last messen.','Restore funktioniert in einer leeren Umgebung; Ausfälle werden bemerkt; Antwortzeiten, Speicherbedarf und Kosten sind für die Zielgröße dokumentiert.')
task('P1-08','Android Auto abschließen oder zurückstellen','Prüfen / entscheiden','Den dokumentierten DHU-Verbindungsfehler beheben. Mit echten Pushes Vorlesen, Sprachantwort und Gelesen-Markierung testen. Bei offener Abnahme nicht als fertige Funktion bewerben.','Ein vollständiger Nachrichtenablauf funktioniert im DHU bzw. im Fahrzeug im Stand; alternativ ist Android Auto ausdrücklich außerhalb von Version 1.0.')
task('P1-09','Produktname und Release-Paket festlegen','Einrichten','Traffic Jam oder Stauplausch als endgültigen Namen wählen; Paket-ID vor Veröffentlichung festlegen. Release-Signierung, Versionsnummern, Maps-/Firebase-Zuordnung und Produktionsadresse konfigurieren.','Signiertes Release-Bundle installiert und aktualisiert sich; Karte, Login und Push funktionieren mit dem Release-Zertifikat; Debug-Hilfen fehlen.')
task('P1-10','Store-Auftritt und aktuelle Vorgaben prüfen','Einrichten','Beschreibung, Screenshots, Icon, Support- und Datenschutzseite vorbereiten. Aktuelle Store-Vorgaben für Datenangaben, Kontolöschung, Standort, Nutzerinhalte und Android Auto prüfen.','Store-Angaben entsprechen dem tatsächlichen Verhalten; erforderliche Nachweise und Testzugänge sind vollständig. Prüfung erfolgt nach den dann gültigen Regeln.')
task('P1-11','Geschlossene Beta und Freigabe','Einrichten / prüfen','Mit kleiner Testgruppe auf verschiedenen Android-Geräten testen. Fehler priorisieren, korrigieren und erneut prüfen; Update und Rückkehr zur vorherigen Backend-Version proben.','Keine offenen kritischen Fehler; Kernabläufe und Rückfallplan sind abgenommen; verantwortliche Person gibt genau den getesteten Release-Stand frei.')
end()
page(5,'Reihenfolge und Abnahme','Neue Funktionen erst ergänzen, wenn die vorhandenen Abläufe stabil sind.')
para('Empfohlene Reihenfolge',bold)
para('<b>1.</b> P0-01/02: reproduzierbarer Stand, Erreichbarkeit und Datenbank.<br/><b>2.</b> P0-03 bis P0-09: Konto, Datenschutz, Schutz und echte Pushes.<br/><b>3.</b> P1-01 bis P1-05: Funktionen auf Geräten abnehmen.<br/><b>4.</b> P1-06/07: produktive Umgebung, Wiederherstellung und Last.<br/><b>5.</b> P1-08 bis P1-11: Umfang festziehen, Release, Store und Beta.')
para('P2 - Nur bei Bedarf nach Version 1.0',bold)
para('<b>Straßenzuordnung / Map Matching:</b> erst vorziehen, wenn Feldtests Fehlzuordnungen an Parallelstraßen, Brücken oder Kreuzungen belegen. Kosten, Datennutzung und Betriebsaufwand vorher bewerten.<br/><br/><b>Zusätzliche Spiele und Komfortfunktionen:</b> kein erkennbarer Blocker für den HTML-Funktionsumfang. Rückmeldungen der Beta abwarten.<br/><br/><b>Größere Skalierung:</b> mehrere Server und verteilte Limits erst nach Lastmessung planen; Betrieb für die vereinbarte Zielgröße muss vorher stabil sein.')
para('Freigabe-Check für Version 1.0',bold)
for line in [
'Alle P0-Punkte erledigt; P1-Punkte abgenommen oder mit begründetem, ausdrücklich reduziertem Veröffentlichungsumfang abgeschlossen.',
'Aktuelle automatisierte Tests grün; dokumentierte Gerätetests und produktionsnaher Release-Test bestanden.',
'Kein Testmodus, keine Testkonten/Testmeldungen im öffentlichen Betrieb; gültige Release-Konfiguration.',
'Betreiber, Support, Moderation, Datenschutz, Backup und Wiederherstellung sind organisiert.',
'Keine offenen kritischen Fehler bei Datenzugriff, Fahrsperre, Datenverlust oder Zustellung.'
]:
 para('[  ] '+line,sty)
para('Beleggrundlage und Grenzen',bold)
para('Geprüfte Projektquellen: docs/phase5-stand.md bis phase8-stand.md; docs/umbau-entwurf-stand.md; docs/fahrtrichtung-strassenkontext-todo.txt; docs/DEVELOPMENT_SETUP.md; Android-Karten-, Chat-, Spiel-, Sprach- und Datenschutzcode; Backend app.ts sowie jams/, games/ und privacy/. Ergänzend: Stauplausch.html.',small)
para('Die Berichte enthalten teilweise ältere offene Punkte, die spätere Nachträge bereits erledigen. Diese Liste berücksichtigt das: Beispielsweise sind Gruppen-Zähler, Sprachnachrichten, Kennzeichen-Duell und Verkehrsmeldungs-Push bereits implementiert. Hosting- und Store-Zustand wurden nicht extern geprüft. Zeit- und Kostenaufwand müssen nach Auswahl von Hosting und E-Mail-Dienst geschätzt werden.',small)
end()
c.save()
r=PdfReader(str(out))
assert len(r.pages)==5
for p in r.pages: assert len(p.extract_text())>500
print(str(out))
print('5 pages; text extraction verified')
