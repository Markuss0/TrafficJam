/**
 * Licence plate codes for the plate duel. `country` is the international vehicle code shown on
 * the plate; "INT" groups the country codes themselves ("Welches Land ist SK?").
 */
export type PlateCountry = "A" | "D" | "CH" | "I" | "SLO" | "SK" | "INT";

export const PLATE_CODES: Readonly<Record<PlateCountry, ReadonlyArray<readonly [code: string, name: string]>>> = {
  A: [
    ["W", "Wien"], ["G", "Graz"], ["L", "Linz"], ["S", "Salzburg"], ["I", "Innsbruck"],
    ["K", "Klagenfurt"], ["VI", "Villach"], ["WE", "Wels"], ["P", "St. Pölten"],
    ["KS", "Krems an der Donau"], ["SR", "Steyr"], ["WN", "Wiener Neustadt"], ["E", "Eisenstadt"],
    ["BN", "Baden"], ["MD", "Mödling"], ["BL", "Bruck an der Leitha"], ["KO", "Korneuburg"],
    ["TU", "Tulln"], ["GF", "Gänserndorf"], ["MI", "Mistelbach"], ["NK", "Neunkirchen"],
    ["AM", "Amstetten"], ["ZT", "Zwettl"], ["HO", "Horn"], ["HL", "Hollabrunn"], ["ME", "Melk"],
    ["LF", "Lilienfeld"], ["SB", "Scheibbs"], ["WT", "Waidhofen an der Thaya"], ["GD", "Gmünd"],
    ["PL", "St. Pölten-Land"], ["KR", "Krems-Land"], ["ND", "Neusiedl am See"], ["MA", "Mattersburg"],
    ["OP", "Oberpullendorf"], ["OW", "Oberwart"], ["GS", "Güssing"], ["JE", "Jennersdorf"],
    ["EU", "Eisenstadt-Umgebung"], ["GU", "Graz-Umgebung"], ["LB", "Leibnitz"], ["WZ", "Weiz"],
    ["HF", "Hartberg-Fürstenfeld"], ["SO", "Südoststeiermark"], ["DL", "Deutschlandsberg"],
    ["VO", "Voitsberg"], ["LE", "Leoben"], ["BM", "Bruck-Mürzzuschlag"], ["MT", "Murtal"],
    ["LI", "Liezen"], ["MU", "Murau"], ["LL", "Linz-Land"], ["WL", "Wels-Land"], ["SE", "Steyr-Land"],
    ["VB", "Vöcklabruck"], ["GM", "Gmunden"], ["BR", "Braunau am Inn"], ["RI", "Ried im Innkreis"],
    ["SD", "Schärding"], ["GR", "Grieskirchen"], ["EF", "Eferding"], ["UU", "Urfahr-Umgebung"],
    ["FR", "Freistadt"], ["PE", "Perg"], ["KI", "Kirchdorf an der Krems"], ["RO", "Rohrbach"],
    ["SL", "Salzburg-Umgebung"], ["HA", "Hallein"], ["JO", "St. Johann im Pongau"], ["ZE", "Zell am See"],
    ["TA", "Tamsweg"], ["IL", "Innsbruck-Land"], ["KU", "Kufstein"], ["SZ", "Schwaz"], ["KB", "Kitzbühel"],
    ["LZ", "Lienz"], ["IM", "Imst"], ["LA", "Landeck"], ["RE", "Reutte"], ["B", "Bregenz"],
    ["DO", "Dornbirn"], ["FK", "Feldkirch"], ["BZ", "Bludenz"], ["KL", "Klagenfurt-Land"],
    ["VL", "Villach-Land"], ["SV", "Sankt Veit an der Glan"], ["WO", "Wolfsberg"],
    ["SP", "Spittal an der Drau"], ["FE", "Feldkirchen"], ["HE", "Hermagor"], ["VK", "Völkermarkt"]
  ],
  D: [
    ["M", "München"], ["B", "Berlin"], ["HH", "Hamburg"], ["K", "Köln"], ["F", "Frankfurt am Main"],
    ["S", "Stuttgart"], ["N", "Nürnberg"], ["R", "Regensburg"], ["A", "Augsburg"], ["DD", "Dresden"],
    ["L", "Leipzig"], ["PA", "Passau"], ["RO", "Rosenheim"], ["BGL", "Berchtesgadener Land"],
    ["LI", "Lindau"], ["TS", "Traunstein"], ["AÖ", "Altötting"], ["DEG", "Deggendorf"],
    ["FRG", "Freyung-Grafenau"], ["OA", "Oberallgäu"], ["GAP", "Garmisch-Partenkirchen"],
    ["MÜ", "Mühldorf am Inn"], ["LA", "Landshut"], ["IN", "Ingolstadt"]
  ],
  CH: [
    ["ZH", "Zürich"], ["BE", "Bern"], ["SG", "St. Gallen"], ["GR", "Graubünden"], ["TI", "Tessin"],
    ["LU", "Luzern"], ["BS", "Basel-Stadt"], ["GE", "Genf"], ["VS", "Wallis"], ["AG", "Aargau"],
    ["TG", "Thurgau"], ["AR", "Appenzell Ausserrhoden"], ["FR", "Freiburg"], ["VD", "Waadt"],
    ["ZG", "Zug"], ["SH", "Schaffhausen"]
  ],
  I: [
    ["BZ", "Bozen"], ["TN", "Trient"], ["VR", "Verona"], ["MI", "Mailand"], ["UD", "Udine"],
    ["VE", "Venedig"], ["TS", "Triest"], ["RM", "Rom"], ["TO", "Turin"], ["BL", "Belluno"],
    ["PD", "Padua"], ["BS", "Brescia"], ["BG", "Bergamo"], ["FI", "Florenz"], ["NA", "Neapel"],
    ["GO", "Görz"]
  ],
  SLO: [
    ["LJ", "Ljubljana"], ["MB", "Maribor"], ["KP", "Koper"], ["CE", "Celje"], ["KR", "Kranj"],
    ["NM", "Novo mesto"], ["MS", "Murska Sobota"], ["GO", "Nova Gorica"], ["KK", "Krško"],
    ["PO", "Postojna"], ["SG", "Slovenj Gradec"]
  ],
  SK: [
    ["BA", "Bratislava"], ["KE", "Košice"], ["TT", "Trnava"], ["NR", "Nitra"], ["ZA", "Žilina"],
    ["BB", "Banská Bystrica"], ["PO", "Prešov"], ["TN", "Trenčín"], ["MA", "Malacky"], ["SC", "Senec"],
    ["PK", "Pezinok"], ["DS", "Dunajská Streda"]
  ],
  INT: [
    ["A", "Österreich"], ["D", "Deutschland"], ["CH", "Schweiz"], ["I", "Italien"], ["SLO", "Slowenien"],
    ["SK", "Slowakei"], ["CZ", "Tschechien"], ["H", "Ungarn"], ["FL", "Liechtenstein"], ["HR", "Kroatien"],
    ["PL", "Polen"]
  ]
};

/** Countries besides Austria that questions are drawn from. */
export const NEIGHBOUR_POOLS: readonly PlateCountry[] = ["D", "CH", "I", "SLO", "SK", "INT"];
