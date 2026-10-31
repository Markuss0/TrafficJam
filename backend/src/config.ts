export interface ServerConfig {
  host: string;
  port: number;
}

export function loadServerConfig(environment: NodeJS.ProcessEnv = process.env): ServerConfig {
  const portValue = environment.PORT ?? "3000";
  const port = Number.parseInt(portValue, 10);

  if (!Number.isInteger(port) || port < 1 || port > 65_535) {
    throw new Error(`PORT must be an integer between 1 and 65535, received: ${portValue}`);
  }

  return {
    // On Railway the server must listen on all interfaces; locally it stays private.
    host: environment.HOST ?? (isRailway(environment) ? "0.0.0.0" : "127.0.0.1"),
    port
  };
}

function isRailway(environment: NodeJS.ProcessEnv): boolean {
  return Boolean(environment.RAILWAY_ENVIRONMENT_ID ?? environment.RAILWAY_ENVIRONMENT);
}
