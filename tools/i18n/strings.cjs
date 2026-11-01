// All app texts. German is the base; the other languages are machine translations
// that should be checked by native speakers (see docs/mehrsprachigkeit.md).
// One file per app area in ./strings/, each exporting { key: { de, en, it, hu, sl, hr, cs, pl, tr } }.
// Languages added later (fr, es, nl, ro, pt) have one file each in ./translations/: { key: text }.
const fs = require("fs");
const path = require("path");

const LANGUAGES = ["de", "en", "it", "hu", "sl", "hr", "cs", "pl", "tr", "fr", "es", "nl", "ro", "pt"];

const STRINGS = {};
const folder = path.join(__dirname, "strings");
for (const file of fs.readdirSync(folder).filter((name) => name.endsWith(".cjs")).sort()) {
  for (const [key, entry] of Object.entries(require(path.join(folder, file)))) {
    if (STRINGS[key]) throw new Error(`Duplicate key ${key} in ${file}`);
    STRINGS[key] = entry;
  }
}

const translations = path.join(__dirname, "translations");
for (const file of fs.readdirSync(translations).filter((name) => name.endsWith(".cjs")).sort()) {
  const language = path.basename(file, ".cjs");
  for (const [key, text] of Object.entries(require(path.join(translations, file)))) {
    if (!STRINGS[key]) throw new Error(`Unknown key ${key} in translations/${file}`);
    STRINGS[key][language] = text;
  }
}

module.exports = { LANGUAGES, STRINGS };
