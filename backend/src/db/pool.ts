import { Pool } from "pg";
import { loadDatabaseConfig } from "./config.js";

export function createDatabasePool(): Pool {
  return new Pool({
    ...loadDatabaseConfig(),
    max: 10,
    idleTimeoutMillis: 30_000,
    connectionTimeoutMillis: 5_000
  });
}
