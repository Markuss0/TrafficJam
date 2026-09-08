import { createApp } from "./app.js";
import { loadServerConfig } from "./config.js";

const config = loadServerConfig();
const server = createApp();

server.listen(config.port, config.host, () => {
  console.log(`Traffic Jam backend listening on http://${config.host}:${config.port}`);
});

function shutDown(signal: string): void {
  console.log(`${signal} received, shutting down`);
  server.close((error) => {
    if (error) {
      console.error(error);
      process.exitCode = 1;
    }
  });
}

process.on("SIGINT", () => shutDown("SIGINT"));
process.on("SIGTERM", () => shutDown("SIGTERM"));
