// "✨ Was ist los?": AI summary of the jam group chat.
// All 14 languages per entry: de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt.
const t = (de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt) => ({ de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt });

module.exports = {
  jam_summary_button: t("✨ Was ist los?", "✨ What's going on?", "✨ Cosa succede?", "✨ Mi történik?", "✨ Kaj se dogaja?", "✨ Što se događa?",
    "✨ Co se děje?", "✨ Co się dzieje?", "✨ Neler oluyor?", "✨ Que se passe-t-il ?", "✨ ¿Qué pasa?", "✨ Wat is er aan de hand?",
    "✨ Ce se întâmplă?", "✨ O que se passa?"),
  jam_summary_empty: t("Noch keine Nachrichten in der letzten Stunde.", "No messages in the last hour yet.", "Ancora nessun messaggio nell'ultima ora.",
    "Az elmúlt órában még nem volt üzenet.", "V zadnji uri še ni sporočil.", "U zadnjih sat vremena još nema poruka.",
    "Za poslední hodinu zatím žádné zprávy.", "W ostatniej godzinie nie ma jeszcze wiadomości.", "Son bir saatte henüz mesaj yok.",
    "Pas encore de messages dans la dernière heure.", "Todavía no hay mensajes en la última hora.", "Nog geen berichten in het afgelopen uur.",
    "Încă niciun mesaj în ultima oră.", "Ainda não há mensagens na última hora."),
  jam_summary_unavailable: t("Die Zusammenfassung ist noch nicht verfügbar.", "The summary is not available yet.", "Il riepilogo non è ancora disponibile.",
    "Az összefoglaló még nem érhető el.", "Povzetek še ni na voljo.", "Sažetak još nije dostupan.", "Shrnutí zatím není k dispozici.",
    "Podsumowanie nie jest jeszcze dostępne.", "Özet henüz kullanılamıyor.", "Le résumé n'est pas encore disponible.",
    "El resumen todavía no está disponible.", "De samenvatting is nog niet beschikbaar.", "Rezumatul nu este încă disponibil.",
    "O resumo ainda não está disponível."),
  jam_summary_wait: t("Bitte kurz warten und dann nochmal fragen.", "Please wait a moment and ask again.", "Attendi un momento e chiedi di nuovo.",
    "Várj egy kicsit, majd kérdezz újra.", "Počakaj trenutek in vprašaj znova.", "Pričekaj trenutak pa pitaj ponovno.",
    "Chvíli počkej a zeptej se znovu.", "Poczekaj chwilę i zapytaj ponownie.", "Biraz bekleyip tekrar sor.",
    "Attends un instant et redemande.", "Espera un momento y vuelve a preguntar.", "Wacht even en vraag het opnieuw.",
    "Așteaptă puțin și întreabă din nou.", "Espera um pouco e pergunta de novo."),
  jam_summary_failed: t("Die Zusammenfassung hat nicht geklappt.", "The summary did not work.", "Il riepilogo non è riuscito.",
    "Az összefoglaló nem sikerült.", "Povzetek ni uspel.", "Sažetak nije uspio.", "Shrnutí se nepovedlo.", "Podsumowanie się nie udało.",
    "Özet oluşturulamadı.", "Le résumé n'a pas fonctionné.", "El resumen no ha funcionado.", "De samenvatting is mislukt.",
    "Rezumatul nu a reușit.", "O resumo não funcionou."),
  jam_summary_ai_hint: t("KI-Zusammenfassung der letzten Nachrichten, kann Fehler enthalten.", "AI summary of recent messages, may contain mistakes.",
    "Riepilogo IA degli ultimi messaggi, può contenere errori.", "MI-összefoglaló a legutóbbi üzenetekről, tartalmazhat hibákat.",
    "Povzetek UI zadnjih sporočil, lahko vsebuje napake.", "AI sažetak zadnjih poruka, može sadržavati pogreške.",
    "Shrnutí posledních zpráv pomocí AI, může obsahovat chyby.", "Podsumowanie AI ostatnich wiadomości, może zawierać błędy.",
    "Son mesajların yapay zekâ özeti, hata içerebilir.", "Résumé IA des derniers messages, peut contenir des erreurs.",
    "Resumen IA de los últimos mensajes, puede contener errores.", "AI-samenvatting van recente berichten, kan fouten bevatten.",
    "Rezumat AI al ultimelor mesaje, poate conține erori.", "Resumo IA das últimas mensagens, pode conter erros.")
};
