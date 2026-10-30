// System messages written by the server (sent as code + arguments, shown in the app language).
const t = (de, en, it, hu, sl, hr, cs, pl, tr) => ({ de, en, it, hu, sl, hr, cs, pl, tr });

module.exports = {
  sys_jam_joined: t("%1$s ist der Gruppe beigetreten.", "%1$s joined the group.", "%1$s si è unito al gruppo.", "%1$s csatlakozott a csoporthoz.",
    "%1$s se je pridružil skupini.", "%1$s se pridružio grupi.", "%1$s se připojil ke skupině.", "%1$s dołączył do grupy.", "%1$s gruba katıldı."),
  sys_jam_left: t("%1$s hat die Gruppe verlassen.", "%1$s left the group.", "%1$s ha lasciato il gruppo.", "%1$s kilépett a csoportból.",
    "%1$s je zapustil skupino.", "%1$s je napustio grupu.", "%1$s opustil skupinu.", "%1$s opuścił grupę.", "%1$s gruptan ayrıldı."),
  sys_jam_auto_added: t("%1$s wurde automatisch hinzugefügt.", "%1$s was added automatically.", "%1$s è stato aggiunto automaticamente.",
    "%1$s automatikusan hozzáadva.", "%1$s je bil samodejno dodan.", "%1$s je automatski dodan.", "%1$s byl přidán automaticky.",
    "%1$s został dodany automatycznie.", "%1$s otomatik olarak eklendi."),
  sys_jam_report: t("⚠️ %1$s meldet: %2$s", "⚠️ %1$s reports: %2$s", "⚠️ %1$s segnala: %2$s", "⚠️ %1$s jelenti: %2$s", "⚠️ %1$s prijavlja: %2$s",
    "⚠️ %1$s prijavljuje: %2$s", "⚠️ %1$s hlásí: %2$s", "⚠️ %1$s zgłasza: %2$s", "⚠️ %1$s bildiriyor: %2$s"),
  sys_jam_report_text: t("⚠️ %1$s meldet: %2$s – „%3$s“", "⚠️ %1$s reports: %2$s – “%3$s”", "⚠️ %1$s segnala: %2$s – “%3$s”",
    "⚠️ %1$s jelenti: %2$s – „%3$s”", "⚠️ %1$s prijavlja: %2$s – »%3$s«", "⚠️ %1$s prijavljuje: %2$s – „%3$s”", "⚠️ %1$s hlásí: %2$s – „%3$s“",
    "⚠️ %1$s zgłasza: %2$s – „%3$s”", "⚠️ %1$s bildiriyor: %2$s – “%3$s”"),
  sys_game_won: t("%1$s: %2$s gewinnt gegen %3$s", "%1$s: %2$s wins against %3$s", "%1$s: %2$s vince contro %3$s", "%1$s: %2$s nyer %3$s ellen",
    "%1$s: %2$s zmaga proti %3$s", "%1$s: %2$s pobjeđuje protiv %3$s", "%1$s: %2$s vyhrává proti %3$s", "%1$s: %2$s wygrywa z %3$s",
    "%1$s: %2$s, %3$s karşısında kazandı"),
  sys_game_won_score: t("%1$s: %2$s gewinnt %4$s gegen %3$s", "%1$s: %2$s wins %4$s against %3$s", "%1$s: %2$s vince %4$s contro %3$s",
    "%1$s: %2$s %4$s-ra nyer %3$s ellen", "%1$s: %2$s zmaga %4$s proti %3$s", "%1$s: %2$s pobjeđuje %4$s protiv %3$s",
    "%1$s: %2$s vyhrává %4$s proti %3$s", "%1$s: %2$s wygrywa %4$s z %3$s", "%1$s: %2$s, %3$s karşısında %4$s kazandı"),
  sys_game_draw: t("%1$s: Unentschieden", "%1$s: draw", "%1$s: pareggio", "%1$s: döntetlen", "%1$s: neodločeno", "%1$s: neriješeno",
    "%1$s: remíza", "%1$s: remis", "%1$s: berabere"),
  sys_game_draw_score: t("%1$s: Unentschieden %2$s", "%1$s: draw %2$s", "%1$s: pareggio %2$s", "%1$s: döntetlen %2$s", "%1$s: neodločeno %2$s",
    "%1$s: neriješeno %2$s", "%1$s: remíza %2$s", "%1$s: remis %2$s", "%1$s: berabere %2$s")
};
