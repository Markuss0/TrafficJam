// Vehicle type (car, truck, motorcycle): registration, profile, driver sheet and map filter.
// All 14 languages per entry: de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt.
const t = (de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt) => ({ de, en, it, hu, sl, hr, cs, pl, tr, fr, es, nl, ro, pt });

module.exports = {
  vehicle_title: t("Ich fahre", "I drive", "Guido", "Ezzel vezetek", "Vozim", "Vozim", "Jezdím", "Jeżdżę", "Kullandığım araç", "Je conduis",
    "Conduzco", "Ik rijd", "Conduc", "Conduzo"),
  vehicle_car: t("PKW", "Car", "Auto", "Autó", "Avto", "Auto", "Auto", "Samochód", "Otomobil", "Voiture", "Coche", "Auto", "Mașină", "Carro"),
  vehicle_truck: t("LKW", "Truck", "Camion", "Kamion", "Tovornjak", "Kamion", "Nákladní auto", "Ciężarówka", "Kamyon", "Camion", "Camión",
    "Vrachtwagen", "Camion", "Camião"),
  vehicle_motorcycle: t("Motorrad", "Motorcycle", "Moto", "Motor", "Motor", "Motocikl", "Motorka", "Motocykl", "Motosiklet", "Moto", "Moto",
    "Motor", "Motocicletă", "Mota"),
  vehicle_save_failed: t("Die Fahrzeugart konnte nicht gespeichert werden.", "The vehicle type could not be saved.",
    "Non è stato possibile salvare il tipo di veicolo.", "A járműtípust nem sikerült menteni.", "Vrste vozila ni bilo mogoče shraniti.",
    "Vrstu vozila nije moguće spremiti.", "Typ vozidla se nepodařilo uložit.", "Nie udało się zapisać rodzaju pojazdu.",
    "Araç türü kaydedilemedi.", "Le type de véhicule n'a pas pu être enregistré.", "No se ha podido guardar el tipo de vehículo.",
    "Het voertuigtype kon niet worden opgeslagen.", "Tipul vehiculului nu a putut fi salvat.", "Não foi possível guardar o tipo de veículo."),
  filter_vehicles: t("Fahrzeuge", "Vehicles", "Veicoli", "Járművek", "Vozila", "Vozila", "Vozidla", "Pojazdy", "Araçlar", "Véhicules",
    "Vehículos", "Voertuigen", "Vehicule", "Veículos")
};
