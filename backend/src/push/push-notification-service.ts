import { applicationDefault, initializeApp, type App } from "firebase-admin/app";
import { getMessaging, type Messaging } from "firebase-admin/messaging";
import type { Pool } from "pg";
import type { IncomingMessageRequest, RespondedMessageRequest } from "../realtime/events.js";
import type { Game } from "../games/types.js";

export class PushNotificationService {
  private constructor(
    private readonly pool: Pool,
    private readonly messaging: Messaging | null
  ) {}

  static create(pool: Pool, environment: NodeJS.ProcessEnv = process.env): PushNotificationService {
    const projectId = environment.FIREBASE_PROJECT_ID?.trim();
    if (!projectId) {
      console.warn("Push notifications disabled: FIREBASE_PROJECT_ID is not configured");
      return new PushNotificationService(pool, null);
    }
    const app: App = initializeApp({ credential: applicationDefault(), projectId });
    return new PushNotificationService(pool, getMessaging(app));
  }

  async sendMessageRequest(recipientUserId: string, request: IncomingMessageRequest): Promise<void> {
    await this.sendToUser(recipientUserId, {
      title: "Neue Nachrichtenanfrage",
      body: `${request.senderUsername} möchte dir eine Nachricht senden.`,
      data: {
        type: "message_request",
        requestId: request.id,
        senderUserId: request.senderUserId,
        senderUsername: request.senderUsername
      }
    });
  }

  async sendMessageRequestAccepted(senderUserId: string, request: RespondedMessageRequest): Promise<void> {
    if (request.status !== "accepted" || !request.conversationId) return;
    await this.sendToUser(senderUserId, {
      title: "Anfrage angenommen",
      body: `${request.recipientUsername} hat deine Nachrichtenanfrage angenommen.`,
      data: {
        type: "message_request_accepted",
        requestId: request.id,
        conversationId: request.conversationId
      }
    });
  }

  async sendGameInvite(recipientUserId: string, inviterUsername: string, game: Game): Promise<void> {
    const gameName = {
      tic_tac_toe: "Tic-Tac-Toe",
      connect_four: "Vier gewinnt",
      rock_paper_scissors: "Schere, Stein, Papier",
      plate_duel: "Kennzeichen-Duell"
    }[game.type];
    await this.sendToUser(recipientUserId, {
      title: "Spieleinladung",
      body: `${inviterUsername} möchte mit dir ${gameName} spielen.`,
      data: { type: "game_invite", conversationId: game.conversationId, gameId: game.id }
    });
  }

  async sendJamJoined(userId: string, groupId: string, groupName: string): Promise<void> {
    await this.sendToUser(userId, {
      title: "Du stehst im Stau",
      body: `Du wurdest automatisch zur Stau-Gruppe „${groupName}“ hinzugefügt.`,
      data: { type: "jam_joined", groupId }
    });
  }

  async sendNewMessage(
    recipientUserId: string,
    conversationId: string,
    senderUsername: string,
    preview: string
  ): Promise<void> {
    await this.sendToUser(recipientUserId, {
      title: senderUsername,
      body: preview,
      data: { type: "new_message", conversationId, senderUsername }
    });
  }

  private async sendToUser(
    userId: string,
    content: { title: string; body: string; data: Record<string, string> }
  ): Promise<void> {
    if (!this.messaging) return;
    const result = await this.pool.query<{ token: string }>(
      "SELECT token FROM device_push_tokens WHERE user_id = $1",
      [userId]
    );
    if (result.rows.length === 0) return;

    const response = await this.messaging.sendEachForMulticast({
      tokens: result.rows.map((row) => row.token),
      notification: { title: content.title, body: content.body },
      data: content.data,
      android: {
        priority: "high",
        notification: { channelId: "messages" }
      }
    });
    const invalidTokens = response.responses.flatMap((item, index) => {
      const code = item.error?.code;
      return code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
        ? [result.rows[index]!.token] : [];
    });
    if (invalidTokens.length > 0) {
      await this.pool.query("DELETE FROM device_push_tokens WHERE token = ANY($1::text[])", [invalidTokens]);
    }
  }
}
