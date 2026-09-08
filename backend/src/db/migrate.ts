import { createHash } from "node:crypto";
import { readdir, readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { Client } from "pg";
import { loadDatabaseConfig } from "./config.js";

const migrationDirectory = fileURLToPath(new URL("../../migrations/", import.meta.url));
const migrationFilePattern = /^\d{6}_[a-z0-9_]+\.sql$/;

interface AppliedMigration {
  version: string;
  checksum: string;
}

async function migrate(): Promise<void> {
  const client = new Client(loadDatabaseConfig());
  await client.connect();

  try {
    await client.query("SELECT pg_advisory_lock(hashtext('traffic-jam-migrations'))");
    await client.query(`
      CREATE TABLE IF NOT EXISTS schema_migrations (
        version text PRIMARY KEY,
        checksum text NOT NULL,
        applied_at timestamptz NOT NULL DEFAULT now()
      )
    `);

    const result = await client.query<AppliedMigration>(
      "SELECT version, checksum FROM schema_migrations"
    );
    const applied = new Map(result.rows.map((row) => [row.version, row.checksum]));
    const files = (await readdir(migrationDirectory))
      .filter((file) => migrationFilePattern.test(file))
      .sort();

    for (const file of files) {
      const sql = await readFile(`${migrationDirectory}/${file}`, "utf8");
      const checksum = createHash("sha256").update(sql).digest("hex");
      const previousChecksum = applied.get(file);

      if (previousChecksum) {
        if (previousChecksum !== checksum) throw new Error(`Applied migration was modified: ${file}`);
        continue;
      }

      await client.query("BEGIN");
      try {
        await client.query(sql);
        await client.query(
          "INSERT INTO schema_migrations (version, checksum) VALUES ($1, $2)",
          [file, checksum]
        );
        await client.query("COMMIT");
        console.log(`Applied migration: ${file}`);
      } catch (error) {
        await client.query("ROLLBACK");
        throw error;
      }
    }

    console.log("Database migrations are up to date");
  } finally {
    await client.query("SELECT pg_advisory_unlock(hashtext('traffic-jam-migrations'))")
      .catch(() => undefined);
    await client.end();
  }
}

migrate().catch((error: unknown) => {
  console.error(error);
  process.exitCode = 1;
});
