// Notification while the user is online ("Online gehen": location keeps being shared in the background).
const t = (de, en, it, hu, sl, hr, cs, pl, tr) => ({ de, en, it, hu, sl, hr, cs, pl, tr });

module.exports = {
  drive_channel: t("Online", "Online", "Online", "Online", "Online", "Online", "Online", "Online", "Çevrimiçi"),
  drive_channel_description: t("Standortübertragung, solange du in Traffic Jam online bist",
    "Location sharing while you are online in Traffic Jam", "Condivisione della posizione mentre sei online in Traffic Jam",
    "Helymegosztás, amíg online vagy a Traffic Jamben", "Deljenje lokacije, dokler si v Traffic Jam online",
    "Dijeljenje lokacije dok si online u Traffic Jamu", "Sdílení polohy, dokud jsi v Traffic Jam online",
    "Udostępnianie lokalizacji, gdy jesteś online w Traffic Jam", "Traffic Jam'de çevrimiçi olduğun sürece konum paylaşımı"),
  drive_notification_title: t("Du bist online – andere sehen dich auf der Karte", "You are online – others see you on the map",
    "Sei online – gli altri ti vedono sulla mappa", "Online vagy – mások látnak a térképen", "Si online – drugi te vidijo na zemljevidu",
    "Online si – drugi te vide na karti", "Jsi online – ostatní tě vidí na mapě", "Jesteś online – inni widzą cię na mapie",
    "Çevrimiçisin – diğerleri seni haritada görüyor"),
  drive_notification_text: t("Tippe auf „Offline gehen“, um die Standortübertragung zu stoppen.", "Tap “Go offline” to stop sharing your location.",
    "Tocca “Vai offline” per interrompere la condivisione della posizione.", "Koppints az „Offline mód” gombra a helymegosztás leállításához.",
    "Tapni »Pojdi offline«, da ustaviš deljenje lokacije.", "Dodirni „Idi offline” za zaustavljanje dijeljenja lokacije.",
    "Klepni na „Přejít offline“ a sdílení polohy se zastaví.", "Dotknij „Przejdź offline”, aby przestać udostępniać lokalizację.",
    "Konum paylaşımını durdurmak için “Çevrimdışı ol”a dokun.")
};
