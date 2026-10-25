/**
 * TESTDATEN – nur für die lokale Entwicklung.
 *
 *   npm.cmd run dev:jam-seed            setzt 5 langsame Test-Fahrer neben den zuletzt aktiven Fahrer
 *                                       und hält sie aktiv, bis das Skript beendet wird (Strg+C)
 *   npm.cmd run dev:jam-seed -- --remove  löscht alle Test-Fahrer wieder
 *
 * Die Test-Fahrer erkennt man an der E-Mail "jam-seed-N@trafficjam.test" und dem Namen "Test-Stau N".
 * Dazu legt das Skript 3 Test-Verkehrsmeldungen (Text beginnt mit "TESTDATEN", eine mit Beispielfoto)
 * neben den Fahrer; --remove löscht sie mit den Test-Fahrern.
 */
import { readFile } from "node:fs/promises";
import { createDatabasePool } from "../db/pool.js";
import { coarse } from "../jams/cluster.js";
import { ReportPhotoStore } from "../reports/photo-store.js";
import { stripJpegMetadata } from "../reports/photo.js";

const SEED_EMAIL_PATTERN = "jam-seed-%@trafficjam.test";
const CARS = ["VW Golf", "Škoda Octavia", "BMW 320d", "Renault Clio", "Ford Transit"];
const DISTRICTS = ["OW", "W", "G", "BN", "HF"];
const STATUS = ["Geht gar nichts mehr …", "Hat jemand Infos zum Unfall?", null, "Musik-Tipps willkommen", null];
/** Longitude offsets (about 230 m apart at 47° N), forming a short jam heading east. */
const OFFSETS = [-0.006, -0.003, 0.003, 0.006, 0.009];

/** Test reports: type, text, offset from the driver (latitude, longitude), reporter index, with photo. */
const TEST_REPORTS = [
  { type: "roadworks", text: "TESTDATEN: Baustelle, rechte Spur gesperrt", offset: [0.0008, 0.004], reporter: 0, photo: true },
  { type: "accident", text: "TESTDATEN: Auffahrunfall am Pannenstreifen", offset: [-0.0006, 0.007], reporter: 1, photo: false },
  { type: "police", text: "TESTDATEN: Kontrolle nach der Kurve", offset: [0.002, -0.003], reporter: 2, photo: false }
] as const;
const TEST_PHOTO = new URL("../../dev-assets/test-report-photo.jpg", import.meta.url);

const pool = createDatabasePool();
const photoStore = new ReportPhotoStore();

async function removeTestReports(): Promise<number> {
  const deleted = await pool.query<{ photo_file: string | null }>(
    `DELETE FROM traffic_reports WHERE reporter_user_id IN (SELECT id FROM users WHERE email LIKE $1)
     RETURNING photo_file`,
    [SEED_EMAIL_PATTERN]
  );
  for (const row of deleted.rows) if (row.photo_file) await photoStore.remove(row.photo_file);
  return deleted.rowCount ?? 0;
}

async function remove(): Promise<void> {
  console.log(`${await removeTestReports()} Test-Meldungen gelöscht.`);
  const result = await pool.query("DELETE FROM users WHERE email LIKE $1", [SEED_EMAIL_PATTERN]);
  console.log(`${result.rowCount} Test-Fahrer gelöscht.`);
}

async function ensureSeedUsers(): Promise<string[]> {
  const ids: string[] = [];
  for (let index = 0; index < OFFSETS.length; index++) {
    const email = `jam-seed-${index + 1}@trafficjam.test`;
    const user = await pool.query<{ id: string }>(
      `INSERT INTO users (email, password_hash) VALUES ($1, 'dev-seed-no-login')
       ON CONFLICT ((lower(email))) DO UPDATE SET updated_at = now()
       RETURNING id`,
      [email]
    );
    const id = user.rows[0]!.id;
    await pool.query(
      `INSERT INTO profiles (user_id, username, car, plate_district, status_text)
       VALUES ($1, $2, $3, $4, $5)
       ON CONFLICT (user_id) DO NOTHING`,
      [id, `Test-Stau ${index + 1}`, CARS[index], DISTRICTS[index], STATUS[index]]
    );
    ids.push(id);
  }
  return ids;
}

async function placeNearLatestDriver(ids: string[]): Promise<boolean> {
  const target = await pool.query<{ user_id: string; latitude: number; longitude: number }>(
    `SELECT l.user_id, ST_Y(l.position::geometry)::float8 AS latitude, ST_X(l.position::geometry)::float8 AS longitude
     FROM current_driver_locations l JOIN users u ON u.id = l.user_id
     WHERE u.email NOT LIKE $1 AND u.email NOT LIKE 'testfahrer-%' AND l.updated_at >= now() - interval '90 seconds'
     ORDER BY l.updated_at DESC LIMIT 1`,
    [SEED_EMAIL_PATTERN]
  );
  const anchor = target.rows[0];
  if (!anchor) return false;
  for (const [index, id] of ids.entries()) {
    await pool.query(
      `INSERT INTO current_driver_locations (user_id, position, accuracy_meters, speed_meters_per_second,
         bearing_degrees, motion_state, measured_at, updated_at, slow_since)
       VALUES ($1, ST_SetSRID(ST_MakePoint($2, $3), 4326)::geography, 10, $4, 90, 'stationary', now(), now(),
               now() - interval '5 minutes')
       ON CONFLICT (user_id) DO UPDATE SET position = EXCLUDED.position, speed_meters_per_second = EXCLUDED.speed_meters_per_second,
         measured_at = now(), updated_at = now(), slow_since = COALESCE(current_driver_locations.slow_since, EXCLUDED.slow_since)`,
      [id, anchor.longitude + OFFSETS[index]!, anchor.latitude + 0.0004 * (index % 2), 0.5 + index * 0.4]
    );
  }
  // Lets the real driver count as "slow for 3 minutes" right away when they already stand still.
  await pool.query(
    `UPDATE current_driver_locations SET slow_since = LEAST(slow_since, now() - interval '4 minutes')
     WHERE user_id = $1 AND slow_since IS NOT NULL`,
    [anchor.user_id]
  );
  await placeTestReports(ids, anchor);
  return true;
}

let reportsPlaced = false;

/** Creates the test reports once next to the driver and keeps them from expiring. */
async function placeTestReports(ids: string[], anchor: { latitude: number; longitude: number }): Promise<void> {
  if (reportsPlaced) {
    const refreshed = await pool.query(
      `UPDATE traffic_reports SET expires_at = now() + interval '2 hours'
       WHERE reporter_user_id = ANY($1::uuid[]) AND expires_at > now()`,
      [ids]
    );
    // Expired while no real driver was active (or deleted in the app): create them again.
    if (refreshed.rowCount === TEST_REPORTS.length) return;
  }
  await removeTestReports();
  const photo = stripJpegMetadata(await readFile(TEST_PHOTO)).data;
  for (const report of TEST_REPORTS) {
    const photoFile = report.photo ? await photoStore.save(photo) : null;
    await pool.query(
      `INSERT INTO traffic_reports (reporter_user_id, type, position, bearing_degrees, text, photo_file, created_at, expires_at)
       VALUES ($1, $2, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, 90, $5, $6, now() - interval '4 minutes',
               now() + interval '2 hours')`,
      [ids[report.reporter], report.type, coarse(anchor.longitude + report.offset[1]),
       coarse(anchor.latitude + report.offset[0]), report.text, photoFile]
    );
  }
  reportsPlaced = true;
  console.log(`${TEST_REPORTS.length} Test-Meldungen neben dem Fahrer angelegt.`);
}

if (process.argv.includes("--remove")) {
  await remove();
  await pool.end();
} else {
  const ids = await ensureSeedUsers();
  console.log(`${ids.length} Test-Fahrer bereit. Beenden mit Strg+C, entfernen mit --remove.`);
  let lastState = "";
  for (;;) {
    const placed = await placeNearLatestDriver(ids).catch((error: Error) => {
      console.error(error.message);
      return false;
    });
    const state = placed ? "Test-Fahrer stehen neben dem zuletzt aktiven Fahrer." : "Warte auf einen aktiven Fahrer …";
    if (state !== lastState) console.log(state);
    lastState = state;
    await new Promise((resolve) => setTimeout(resolve, 20_000));
  }
}
