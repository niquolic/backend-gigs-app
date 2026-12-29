// Writes the files of src/main/resources/places, loaded in the database by V16__load_places: see docs/places.md.
//   node scripts/build-places.mjs <cities500.json of geonamescache> <admin1.json> <cities.json> <admin2.json of cities.json>
import { readFileSync, writeFileSync } from "node:fs";
import { gzipSync } from "node:zlib";

const [cities, regions, detailedCities, departments] = process.argv.slice(2).map((path) => JSON.parse(readFileSync(path, "utf8")));

/** Other names are kept for the cities that people know under a translated name. */
const MIN_POPULATION_FOR_NAMES = 5000;
/** Overseas departments: they have their own code, but members write "France". */
const DEPARTMENTS_OVERSEAS = { GP: "Guadeloupe", MQ: "Martinique", GF: "Guyane", RE: "La Réunion", YT: "Mayotte" };
/** The source has a few French names in English. */
const FRENCH_NAMES = {
  Brittany: "Bretagne", Normandy: "Normandie", Corsica: "Corse", "Upper Garonne": "Haute-Garonne", "Upper Corsica": "Haute-Corse",
  "South Corsica": "Corse-du-Sud", "Cote d'Or": "Côte-d'Or", "Meurthe et Moselle": "Meurthe-et-Moselle", "Département du Vaucluse": "Vaucluse", "Département du Nord": "Nord",
};
/** Languages in which a member may write a country. */
const LANGUAGES = ["fr", "en", "de", "es", "it", "nl", "pt"];
/** Usual names that are not the official one. */
const COUNTRY_ALIASES = {
  GB: ["Angleterre", "England", "Écosse", "Scotland", "Pays de Galles", "Wales", "Irlande du Nord", "Northern Ireland", "Grande-Bretagne", "Great Britain", "UK", "U.K."],
  US: ["USA", "U.S.A.", "Etats Unis d'Amérique", "United States of America", "Amérique"],
  NL: ["Hollande", "Holland", "The Netherlands"],
  CZ: ["République tchèque", "Czech Republic"],
  IE: ["République d'Irlande", "Republic of Ireland", "Eire"],
  AE: ["Émirats", "UAE", "Dubaï"],
  KR: ["Corée", "Korea", "South Korea"],
  FR: ["France métropolitaine", ...Object.values(DEPARTMENTS_OVERSEAS), "Réunion", "Guyane française"],
  TR: ["Turkey"], MK: ["Macédoine", "Macedonia"], BA: ["Bosnie", "Bosnia"], CD: ["RDC"], HK: ["Hong Kong", "Hong-Kong"], MO: ["Macao", "Macau"],
};

const clean = (text) => text.replace(/[\t\r\n\\]+/g, " ").trim();
const save = (name, rows) => {
  writeFileSync(new URL(`../src/main/resources/places/${name}.tsv.gz`, import.meta.url), gzipSync(rows.map((row) => `${row.join("\t")}\n`).join(""), { level: 9 }));
  console.log(`${name}: ${rows.length}`);
};

const names = (list) => new Map(list.map(({ code, name }) => [code, FRENCH_NAMES[name] ?? name]));
const regionNames = names(regions);
const departmentNames = names(departments);
const position = (country, latitude, longitude) => `${country} ${Number(latitude)} ${Number(longitude)}`;
const departmentOf = new Map(detailedCities.filter(({ country }) => country === "FR").map(({ country, lat, lng, admin1, admin2 }) => [position(country, lat, lng), departmentNames.get(`FR.${admin1}.${admin2}`)]));

function regionOf({ countrycode, admin1code, latitude, longitude }) {
  return DEPARTMENTS_OVERSEAS[countrycode] ?? departmentOf.get(position(countrycode, latitude, longitude)) ?? regionNames.get(`${countrycode}.${admin1code}`) ?? "";
}

/** Leaves out the codes, and the names in another alphabet or copied from one: "LON", "landan". */
const isName = (text) => /^[\u0020-\u024f\u1e00-\u1eff\u2019]{3,}$/.test(text) && !/^\p{Ll}/u.test(text) && text !== text.toUpperCase();

const sorted = Object.values(cities).sort((a, b) => a.geonameid - b.geonameid);
save("cities", sorted.map((city) => [
  city.geonameid, clean(city.name), clean(regionOf(city)), city.countrycode in DEPARTMENTS_OVERSEAS ? "FR" : city.countrycode,
  city.latitude, city.longitude, city.population,
]));
save("city_names", sorted.filter(({ population }) => population >= MIN_POPULATION_FOR_NAMES)
  .flatMap(({ geonameid, name, alternatenames }) => [...new Set(alternatenames.filter(isName).map(clean))].filter((other) => other !== name).map((other) => [geonameid, other])));

const displays = LANGUAGES.map((language) => new Intl.DisplayNames([language], { type: "region", fallback: "none" }));
const codes = [...new Set(sorted.map(({ countrycode }) => countrycode))].filter((code) => !(code in DEPARTMENTS_OVERSEAS)).sort();
save("country_names", codes.flatMap((code) => [...new Set([code, ...displays.map((display) => display.of(code)), ...(COUNTRY_ALIASES[code] ?? [])])].filter(Boolean).map((name) => [clean(name), code])));
