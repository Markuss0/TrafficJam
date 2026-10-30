// Notification while a drive is running.
const t = (de, en, it, hu, sl, hr, cs, pl, tr) => ({ de, en, it, hu, sl, hr, cs, pl, tr });

module.exports = {
  drive_channel: t("Aktive Fahrt", "Active drive", "Viaggio attivo", "Aktív út", "Aktivna vožnja", "Aktivna vožnja", "Aktivní jízda",
    "Aktywna jazda", "Aktif sürüş"),
  drive_channel_description: t("Standortübertragung während einer aktiven Traffic-Jam-Fahrt",
    "Location sharing during an active Traffic Jam drive", "Condivisione della posizione durante un viaggio Traffic Jam attivo",
    "Helymegosztás aktív Traffic Jam út közben", "Deljenje lokacije med aktivno vožnjo Traffic Jam",
    "Dijeljenje lokacije tijekom aktivne Traffic Jam vožnje", "Sdílení polohy během aktivní jízdy Traffic Jam",
    "Udostępnianie lokalizacji podczas aktywnej jazdy Traffic Jam", "Aktif Traffic Jam sürüşü sırasında konum paylaşımı"),
  drive_notification_title: t("Traffic Jam ist während deiner Fahrt aktiv", "Traffic Jam is active during your drive",
    "Traffic Jam è attivo durante il viaggio", "A Traffic Jam aktív az utad alatt", "Traffic Jam je aktiven med vožnjo",
    "Traffic Jam je aktivan tijekom vožnje", "Traffic Jam je během jízdy aktivní", "Traffic Jam działa podczas jazdy",
    "Traffic Jam sürüşün boyunca etkin"),
  drive_notification_text: t("Tippe auf Beenden, um die Standortübertragung zu stoppen.", "Tap End to stop sharing your location.",
    "Tocca Termina per interrompere la condivisione della posizione.", "Koppints a Befejezésre a helymegosztás leállításához.",
    "Tapni Končaj, da ustaviš deljenje lokacije.", "Dodirni Završi za zaustavljanje dijeljenja lokacije.",
    "Klepni na Ukončit a sdílení polohy se zastaví.", "Dotknij Zakończ, aby przestać udostępniać lokalizację.",
    "Konum paylaşımını durdurmak için Bitir'e dokun.")
};
