import type { ClientConfig } from "pg";

function required(environment: NodeJS.ProcessEnv, name: string): string {
  const value = environment[name];
  if (!value) throw new Error(`${name} is required`);
  return value;
}

export function loadDatabaseConfig(environment: NodeJS.ProcessEnv = process.env): ClientConfig {
  // Hosting providers such as Railway hand out a single connection URL.
  const databaseUrl = environment.DATABASE_URL?.trim();
  if (databaseUrl) {
    const ssl = environment.DB_SSL === "true" ? { rejectUnauthorized: false } : undefined;
    return ssl ? { connectionString: databaseUrl, ssl } : { connectionString: databaseUrl };
  }

  const portValue = environment.DB_PORT ?? "5432";
  const port = Number.parseInt(portValue, 10);

  if (!Number.isInteger(port) || port < 1 || port > 65_535) {
    throw new Error(`DB_PORT must be an integer between 1 and 65535, received: ${portValue}`);
  }

  return {
    host: environment.DB_HOST ?? "127.0.0.1",
    port,
    database: required(environment, "DB_NAME"),
    user: required(environment, "DB_USER"),
    password: required(environment, "DB_PASSWORD")
  };
}
