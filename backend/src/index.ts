import { createApp } from "./app.js";
import { AuthService } from "./auth/service.js";
import { loadServerConfig } from "./config.js";
import { createDatabasePool } from "./db/pool.js";
import { LocationCleanupJob } from "./db/location-cleanup.js";
import { RealtimeEventBus } from "./realtime/events.js";
import { TrafficJamSocketServer } from "./realtime/socket-server.js";

const config = loadServerConfig();
const pool = createDatabasePool();
const realtimeEvents = new RealtimeEventBus();
const authService = new AuthService(pool, realtimeEvents);
const server = createApp({ auth: authService });
const socketServer = new TrafficJamSocketServer(server, authService, realtimeEvents);
const locationCleanup = new LocationCleanupJob(pool);

locationCleanup.start();

server.listen(config.port, config.host, () => {
  console.log(`Traffic Jam backend listening on http://${config.host}:${config.port}`);
});

function shutDown(signal: string): void {
  console.log(`${signal} received, shutting down`);
  locationCleanup.stop();
  socketServer.stop();
  server.close(async (error) => {
    if (error) {
      console.error(error);
      process.exitCode = 1;
    }
    await pool.end();
  });
}

process.on("SIGINT", () => shutDown("SIGINT"));
process.on("SIGTERM", () => shutDown("SIGTERM"));
