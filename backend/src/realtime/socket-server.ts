import type { Server as HttpServer } from "node:http";
import { Server as SocketIoServer } from "socket.io";
import type { AuthOperations } from "../auth/types.js";
import { RealtimeEventBus } from "./events.js";

const ACCESS_TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/;

export class TrafficJamSocketServer {
  private readonly io: SocketIoServer;
  private readonly unsubscribe: () => void;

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

    this.unsubscribe = events.onMessageRequestCreated((event) => {
      this.io.to(userRoom(event.recipientUserId)).emit("message-request:created", event.request);
    });
  }

  stop(): void {
    this.unsubscribe();
    this.io.disconnectSockets(true);
  }
}

function userRoom(userId: string): string {
  return `user:${userId}`;
}
