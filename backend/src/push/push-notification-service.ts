import { applicationDefault, initializeApp, type App } from "firebase-admin/app";
import { getMessaging, type Messaging } from "firebase-admin/messaging";
import type { Pool } from "pg";
import type { IncomingMessageRequest, RespondedMessageRequest } from "../realtime/events.js";
import type { Game } from "../games/types.js";
import type { ChatMessage } from "../chat/types.js";
import type { JamMessage } from "../jams/types.js";
import { REPORT_LABELS, type TrafficReportType } from "../reports/types.js";

export interface PushContent {
  title: string;
  body: string;
  data: Record<string, string>;
}

/**
 * Data-only FCM message: the app always builds the notification itself, also in the background.
 * That is required for Android Auto (MessagingStyle with reply and mark-as-read actions).
 */
export function buildPushMessage(tokens: string[], content: PushContent) {
  return {
    tokens,
    data: { ...content.data, title: content.title, body: content.body },
    android: { priority: "high" as const }
  };
}

/** Text read out in the car: voice messages cannot be played there. */
export function messagePreview(kind: string, body: string, senderUsername: string): string {
  if (kind === "voice") return `🎤 Sprachnachricht von ${senderUsername} – am Handy anhören`;
  return body.length > 100 ? `${body.slice(0, 99)}…` : body;
}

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
      plate_duel: "Kennzeichen-Duell",
      jam_quiz: "Stau-Quiz",
      battleship: "Schiffe versenken",
      hangman: "Galgenmännchen",
      word_chain: "Wörter-Kette"
    }[game.type];
    await this.sendToUser(recipientUserId, {
      title: "Spieleinladung",
      body: `${inviterUsername} möchte mit dir ${gameName} spielen.`,
      data: { type: "game_invite", conversationId: game.conversationId, gameId: game.id }
    });
  }

  /** The app shows it in its own language from road and place; title and body are only a fallback. */
  async sendJamInvited(invite: { userId: string; groupId: string; groupName: string; road: string | null; placeName: string | null }): Promise<void> {
    await this.sendToUser(invite.userId, {
      title: "Stau erkannt",
      body: `${invite.groupName} – Stau-Gruppe beitreten?`,
      data: { type: "jam_invited", groupId: invite.groupId, road: invite.road ?? "", placeName: invite.placeName ?? "" }
    });
  }

  /** The app shows it in its own language; title and body are only a fallback. */
  async sendRouteJam(alert: { userId: string; routeName: string; groupId: string; road: string | null; placeName: string | null }): Promise<void> {
    await this.sendToUser(alert.userId, {
      title: "Stau auf deiner Strecke",
      body: alert.routeName,
      data: { type: "route_jam", groupId: alert.groupId, routeName: alert.routeName, road: alert.road ?? "", placeName: alert.placeName ?? "" }
    });
  }

  async sendNewMessage(recipientUserId: string, senderUsername: string, message: ChatMessage): Promise<void> {
    await this.sendToUser(recipientUserId, {
      title: senderUsername,
      body: messagePreview(message.kind, message.body, senderUsername),
      data: {
        type: "new_message",
        conversationId: message.conversationId,
        senderUserId: message.senderUserId,
        senderUsername,
        messageId: message.id,
        kind: message.kind,
        sentAt: message.createdAt
      }
    });
  }

  async sendJamMessage(recipientUserIds: string[], message: JamMessage): Promise<void> {
    const group = await this.pool.query<{ name: string }>("SELECT name FROM jam_groups WHERE id = $1", [message.groupId]);
    const groupName = group.rows[0]?.name ?? "Stau-Gruppe";
    for (const userId of recipientUserIds) {
      if (userId === message.senderUserId) continue;
      await this.sendToUser(userId, {
        title: groupName,
        body: messagePreview(message.kind, message.body, message.senderUsername),
        data: {
          type: "jam_message",
          groupId: message.groupId,
          groupName,
          senderUserId: message.senderUserId,
          senderUsername: message.senderUsername,
          messageId: message.id,
          kind: message.kind,
          sentAt: message.createdAt
        }
      });
    }
  }

  /** Short notice without photo for drivers near a new report. */
  async sendTrafficReport(
    recipientUserIds: string[],
    reportId: string,
    report: { type: TrafficReportType; text: string | null; reporterUserId: string }
  ): Promise<void> {
    for (const userId of recipientUserIds) {
      if (userId === report.reporterUserId) continue;
      await this.sendToUser(userId, {
        title: `⚠️ ${REPORT_LABELS[report.type]} in deiner Nähe`,
        body: report.text ?? "Neue Verkehrsmeldung – Details auf der Karte.",
        data: { type: "traffic_report", reportId, reportType: report.type }
      });
    }
  }

  private async sendToUser(userId: string, content: PushContent): Promise<void> {
    if (!this.messaging) return;
    const result = await this.pool.query<{ token: string }>(
      "SELECT token FROM device_push_tokens WHERE user_id = $1",
      [userId]
    );
    if (result.rows.length === 0) return;

    const response = await this.messaging.sendEachForMulticast(
      buildPushMessage(result.rows.map((row) => row.token), content)
    );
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
