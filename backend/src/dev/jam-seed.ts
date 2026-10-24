/**
 * TESTDATEN – nur für die lokale Entwicklung.
 *
 *   npm.cmd run dev:jam-seed            setzt 5 langsame Test-Fahrer neben den zuletzt aktiven Fahrer
 *                                       und hält sie aktiv, bis das Skript beendet wird (Strg+C)
 *   npm.cmd run dev:jam-seed -- --remove  löscht alle Test-Fahrer wieder
 *
 * Die Test-Fahrer erkennt man an der E-Mail "jam-seed-N@trafficjam.test" und dem Namen "Test-Stau N".
 */
import { createDatabasePool } from "../db/pool.js";

const SEED_EMAIL_PATTERN = "jam-seed-%@trafficjam.test";
const CARS = ["VW Golf", "Škoda Octavia", "BMW 320d", "Renault Clio", "Ford Transit"];
const DISTRICTS = ["OW", "W", "G", "BN", "HF"];
const STATUS = ["Geht gar nichts mehr …", "Hat jemand Infos zum Unfall?", null, "Musik-Tipps willkommen", null];
/** Longitude offsets (about 230 m apart at 47° N), forming a short jam heading east. */
const OFFSETS = [-0.006, -0.003, 0.003, 0.006, 0.009];

const pool = createDatabasePool();

async function remove(): Promise<void> {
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
  return true;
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
