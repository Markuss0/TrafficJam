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
    host: environment.HOST ?? "127.0.0.1",
    port
  };
}
