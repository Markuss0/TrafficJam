import { createApp } from "./app.js";
import { PasswordResetService } from "./auth/password-reset.js";
import { ConsoleMailer } from "./mail/mailer.js";
import { RouteAlertJob, RouteService } from "./routes/service.js";
import { RetentionJob } from "./db/retention-job.js";
import { JamLanesJob, JamLanesService } from "./jams/lanes.js";
import { TestDataService } from "./admin/test-data.js";
import { PoiService, PoiTileJob } from "./pois/service.js";
import { RatingService } from "./ratings/service.js";
import { JamSummaryService } from "./jams/summary.js";
import { LiveService } from "./live/service.js";
import { RoadNameService } from "./places/names.js";
import { AuthService } from "./auth/service.js";
import { ChatService } from "./chat/service.js";
import { GameService } from "./games/service.js";
import { JamService } from "./jams/service.js";
import { RadioService } from "./radio/service.js";
import { ModerationService } from "./moderation/service.js";
import { VoiceStore } from "./voice/store.js";
import { VoiceCleanupJob } from "./voice/cleanup-job.js";
import { JamDetectionJob } from "./jams/detection-job.js";
import { TrafficReportService } from "./reports/service.js";
import { ReportPhotoStore } from "./reports/photo-store.js";
import { TrafficReportCleanupJob } from "./reports/cleanup-job.js";
import { PrivacyService } from "./privacy/service.js";
import { REPORT_LABELS } from "./reports/types.js";
import { loadServerConfig } from "./config.js";
import { createDatabasePool } from "./db/pool.js";
import { LocationCleanupJob } from "./db/location-cleanup.js";
import { RealtimeEventBus } from "./realtime/events.js";
import { TrafficJamSocketServer } from "./realtime/socket-server.js";
import { PushNotificationService } from "./push/push-notification-service.js";

const config = loadServerConfig();
const pool = createDatabasePool();
const realtimeEvents = new RealtimeEventBus();
const authService = new AuthService(pool, realtimeEvents);
const voiceStore = new VoiceStore();
const chatService = new ChatService(pool, authService, realtimeEvents, voiceStore);
const gameService = new GameService(pool, authService, realtimeEvents);
const jamService = new JamService(pool, authService, realtimeEvents, voiceStore);
const routeService = new RouteService(pool, authService, realtimeEvents);
const reportPhotoStore = new ReportPhotoStore();
const trafficReportService = new TrafficReportService(pool, authService, realtimeEvents, reportPhotoStore);
console.log(trafficReportService.voiceUsesAi
  ? "Voice reports: AI classification (Claude Haiku) enabled"
  : "Voice reports: no ANTHROPIC_API_KEY, using keyword matching");
const privacyService = new PrivacyService(pool, authService, voiceStore, reportPhotoStore);
const radioService = new RadioService(pool, authService, realtimeEvents);
const moderationService = new ModerationService(pool, authService, realtimeEvents);
console.log(process.env.ANTHROPIC_API_KEY?.trim()
  ? "Chat filter: word list and AI check (Claude Haiku)"
  : "Chat filter: word list only (no ANTHROPIC_API_KEY)");
const poiService = new PoiService(pool, authService);
const ratingService = new RatingService(pool, authService, (user) => moderationService.isAdmin(user),
  (token, text) => moderationService.checkMessage(token, text));
const server = createApp({
  radio: radioService,
  moderation: moderationService,
  ratings: ratingService,
  jamSummary: new JamSummaryService(pool, authService),
  live: new LiveService(pool, authService),
  pois: poiService,
  roadNames: new RoadNameService(pool, authService),
  testData: new TestDataService(pool, authService, moderationService.adminEmailList, voiceStore, reportPhotoStore),
  passwordReset: new PasswordResetService(pool, new ConsoleMailer()),
  auth: authService, chat: chatService, games: gameService, jams: jamService, routes: routeService, reports: trafficReportService,
  privacy: privacyService
});
const socketServer = new TrafficJamSocketServer(server, authService, realtimeEvents);
const pushNotifications = PushNotificationService.create(pool);
realtimeEvents.onMessageRequestCreated((event) => {
  void pushNotifications.sendMessageRequest(event.recipientUserId, event.request)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onMessageRequestResponded((event) => {
  void pushNotifications.sendMessageRequestAccepted(event.senderUserId, event.request)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onGameUpdated((event) => {
  if (!event.invited) return;
  void pushNotifications.sendGameInvite(event.game.inviteeUserId, event.actorUsername, event.game)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onMessageCreated((event) => {
  if (event.message.kind === "system") return;
  void pushNotifications
    .sendNewMessage(event.recipientUserId, event.senderUsername, event.message)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onJamMessageCreated((event) => {
  if (event.message.kind === "system") return;
  void pushNotifications.sendJamMessage(event.recipientUserIds, event.message)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onRouteJam((event) => {
  void pushNotifications.sendRouteJam(event)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onJamInvited((event) => {
  void pushNotifications.sendJamInvited(event)
    .catch((error) => console.error("Could not send push notification", error));
});
realtimeEvents.onTrafficReportChanged((event) => {
  if (!event.created) return;
  void pushNotifications.sendTrafficReport(event.recipientUserIds, event.reportId, event.created)
    .catch((error) => console.error("Could not send push notification", error));
  const created = event.created;
  // A jam report opens a group first, so the report also shows up in it.
  void (created.type === "jam" ? jamService.openGroupForReport({ ...created, reportId: event.reportId }) : Promise.resolve())
    .then(() => jamService.announceTrafficReport({ ...created, label: REPORT_LABELS[created.type] }))
    .catch((error) => console.error("Could not post traffic report in jam group", error));
});
const locationCleanup = new LocationCleanupJob(pool);
const jamDetection = new JamDetectionJob(jamService);
jamDetection.start();
const routeAlerts = new RouteAlertJob(routeService);
routeAlerts.start();
// Lanes from OpenStreetMap for the jam estimate (OSM_LANES=off switches it off).
const jamLanes = new JamLanesJob(new JamLanesService(pool));
jamLanes.start();
// Rest areas, truck parking and fuel stations from OpenStreetMap (OSM_PLACES=off switches it off).
const poiTiles = new PoiTileJob(poiService);
poiTiles.start();
const voiceCleanup = new VoiceCleanupJob(pool, voiceStore);
voiceCleanup.start();
const reportCleanup = new TrafficReportCleanupJob(pool, reportPhotoStore);
reportCleanup.start();
// Deletes old 1:1 chats, requests, user reports and strikes after 12 months (privacy policy).
const retention = new RetentionJob(pool);
retention.start();

locationCleanup.start();

server.listen(config.port, config.host, () => {
  console.log(`Traffic Jam backend listening on http://${config.host}:${config.port}`);
});

function shutDown(signal: string): void {
  console.log(`${signal} received, shutting down`);
  locationCleanup.stop();
  jamDetection.stop();
  routeAlerts.stop();
  jamLanes.stop();
  poiTiles.stop();
  voiceCleanup.stop();
  reportCleanup.stop();
  retention.stop();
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
