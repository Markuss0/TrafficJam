import type { Server as HttpServer } from "node:http";
import { Server as SocketIoServer } from "socket.io";
import type { AuthOperations } from "../auth/types.js";
import { RealtimeEventBus } from "./events.js";

const ACCESS_TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/;

export class TrafficJamSocketServer {
  private readonly io: SocketIoServer;
  private readonly unsubscribers: Array<() => void>;

  constructor(httpServer: HttpServer, auth: AuthOperations, events: RealtimeEventBus) {
    this.io = new SocketIoServer(httpServer, {
      transports: ["websocket", "polling"]
    });

    this.io.use(async (socket, next) => {
      const token = socket.handshake.auth.token;
      if (typeof token !== "string" || !ACCESS_TOKEN_PATTERN.test(token)) {
        next(new Error("unauthorized"));
        return;
      }

      try {
        const user = await auth.getProfile(token);
        socket.data.userId = user.id;
        next();
      } catch {
        next(new Error("unauthorized"));
      }
    });

    this.io.on("connection", (socket) => {
      const userId = socket.data.userId as string;
      void socket.join(userRoom(userId));
      socket.emit("session:ready", { userId });
    });

    this.unsubscribers = [
      events.onMessageRequestCreated((event) => {
        this.io.to(userRoom(event.recipientUserId)).emit("message-request:created", event.request);
      }),
      events.onMessageRequestResponded((event) => {
        this.io.to(userRoom(event.senderUserId)).emit("message-request:responded", event.request);
      }),
      events.onMessageCreated((event) => {
        // Both rooms, so the sender's other devices stay in sync as well.
        this.io
          .to([userRoom(event.recipientUserId), userRoom(event.message.senderUserId)])
          .emit("message:created", event.message);
      }),
      events.onGameUpdated((event) => {
        this.io
          .to([userRoom(event.game.inviterUserId), userRoom(event.game.inviteeUserId)])
          .emit("game:updated", event.game);
      }),
      events.onJamMessageCreated((event) => {
        if (event.recipientUserIds.length === 0) return;
        this.io.to(event.recipientUserIds.map(userRoom)).emit("jam-message:created", event.message);
      }),
      events.onJamInvited((event) => {
        this.io.to(userRoom(event.userId)).emit("jam:invited", { groupId: event.groupId, groupName: event.groupName });
      }),
      events.onRouteJam((event) => {
        this.io.to(userRoom(event.userId)).emit("route:jam", { routeName: event.routeName, groupId: event.groupId });
      }),
      events.onRadioTransmission(({ recipientUserIds, transmission }) => {
        const { audio, ...meta } = transmission;
        this.io.to(recipientUserIds.map(userRoom)).emit("radio:transmission", { ...meta, audio: audio.toString("base64") });
      }),
      events.onModerationNotice(({ userId, ...notice }) => {
        this.io.to(userRoom(userId)).emit("moderation:notice", notice);
      }),
      events.onTrafficReportChanged((event) => {
        // Only a hint; the app reloads GET /traffic-reports, which applies radius and blocks per reader.
        if (event.recipientUserIds.length === 0) return;
        this.io.to(event.recipientUserIds.map(userRoom)).emit("traffic-report:changed", { reportId: event.reportId });
      })
    ];
  }

  stop(): void {
    for (const unsubscribe of this.unsubscribers) unsubscribe();
    this.io.disconnectSockets(true);
  }
}

function userRoom(userId: string): string {
  return `user:${userId}`;
}
