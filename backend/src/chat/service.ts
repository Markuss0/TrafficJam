import { DatabaseError, type Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import type { RealtimeEventBus } from "../realtime/events.js";
import { VOICE_MESSAGE_LABEL, VoiceStore } from "../voice/store.js";
import {
  type ChatMessage,
  type ChatOperations,
  type ChatUser,
  type ConversationSummary,
  type MessagePage,
  type MessageRequestLists,
  type MessageRequestResponse,
  type MessageRequestSummary,
  type ReportInput,
  BlockedError,
  InvalidTargetError,
  NotFoundError,
  RequestAlreadyHandledError
} from "./types.js";

// $1 is always the current user; `other` is the SQL expression for the other participant.
function noBlockBetween(other: string): string {
  return `NOT EXISTS (
    SELECT 1 FROM user_blocks b
    WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = ${other})
       OR (b.blocker_user_id = ${other} AND b.blocked_user_id = $1)
  )`;
}

interface MessageRow {
  id: string;
  conversation_id: string;
  sender_user_id: string;
  body: string;
  kind: "text" | "system" | "voice";
  voice_duration_ms: number | null;
  system_code?: string | null;
  system_args?: Record<string, string> | null;
  created_at: Date;
}

interface ConversationRow {
  id: string;
  created_at: Date;
  other_id: string;
  other_username: string;
  message_id: string | null;
  message_sender_user_id: string | null;
  message_body: string | null;
  message_kind: "text" | "system" | "voice" | null;
  message_voice_duration_ms: number | null;
  message_system_code: string | null;
  message_system_args: Record<string, string> | null;
  message_created_at: Date | null;
  unread_count: number;
}

export class ChatService implements ChatOperations {
  constructor(
    private readonly pool: Pool,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus,
    private readonly voiceStore: VoiceStore = new VoiceStore()
  ) {}

  async listMessageRequests(accessToken: string): Promise<MessageRequestLists> {
    const user = await this.auth.getProfile(accessToken);
    const otherId = "CASE WHEN r.sender_user_id = $1 THEN r.recipient_user_id ELSE r.sender_user_id END";
    const result = await this.pool.query<{
      id: string;
      status: MessageRequestSummary["status"];
      created_at: Date;
      incoming: boolean;
      other_id: string;
      other_username: string;
    }>(
      `SELECT r.id, r.status, r.created_at, r.recipient_user_id = $1 AS incoming,
              p.user_id AS other_id, COALESCE(p.nickname, p.username) AS other_username
       FROM message_requests r
       JOIN profiles p ON p.user_id = ${otherId}
       WHERE (r.sender_user_id = $1 OR r.recipient_user_id = $1)
         AND r.status = 'pending'
         AND ${noBlockBetween(otherId)}
       ORDER BY r.created_at DESC
       LIMIT 100`,
      [user.id]
    );
    const lists: MessageRequestLists = { incoming: [], outgoing: [] };
    for (const row of result.rows) {
      (row.incoming ? lists.incoming : lists.outgoing).push({
        id: row.id,
        otherUser: { id: row.other_id, username: row.other_username },
        status: row.status,
        createdAt: row.created_at.toISOString()
      });
    }
    return lists;
  }

  async respondToMessageRequest(
    accessToken: string,
    requestId: string,
    accept: boolean
  ): Promise<MessageRequestResponse> {
    const user = await this.auth.getProfile(accessToken);
    const client = await this.pool.connect();
    let response: MessageRequestResponse;
    try {
      await client.query("BEGIN");
      const updated = await client.query<{
        id: string;
        sender_user_id: string;
        sender_username: string;
        status: "accepted" | "rejected";
        created_at: Date;
      }>(
        `UPDATE message_requests r
         SET status = $3, responded_at = now()
         FROM profiles sender
         WHERE r.id = $2
           AND r.recipient_user_id = $1
           AND r.status = 'pending'
           AND sender.user_id = r.sender_user_id
           AND ${noBlockBetween("r.sender_user_id")}
         RETURNING r.id, r.sender_user_id, COALESCE(sender.nickname, sender.username) AS sender_username, r.status, r.created_at`,
        [user.id, requestId, accept ? "accepted" : "rejected"]
      );
      const request = updated.rows[0];
      if (!request) {
        const existing = await client.query(
          "SELECT 1 FROM message_requests WHERE id = $1 AND recipient_user_id = $2",
          [requestId, user.id]
        );
        throw existing.rows.length > 0
          ? new RequestAlreadyHandledError("Request is no longer pending")
          : new NotFoundError("Request not found");
      }

      let conversationId: string | null = null;
      if (accept) {
        const conversation = await client.query<{ id: string }>(
          `INSERT INTO conversations (user_low_id, user_high_id, message_request_id)
           VALUES (LEAST($1::uuid, $2::uuid), GREATEST($1::uuid, $2::uuid), $3)
           ON CONFLICT (user_low_id, user_high_id)
             DO UPDATE SET message_request_id = EXCLUDED.message_request_id
           RETURNING id`,
          [user.id, request.sender_user_id, request.id]
        );
        conversationId = conversation.rows[0]!.id;
      }
      await client.query("COMMIT");

      response = {
        request: {
          id: request.id,
          otherUser: { id: request.sender_user_id, username: request.sender_username },
          status: request.status,
          createdAt: request.created_at.toISOString()
        },
        conversation: conversationId
          ? (await this.findConversations(user.id, conversationId))[0] ?? null
          : null
      };
      this.realtimeEvents?.publishMessageRequestResponded({
        senderUserId: request.sender_user_id,
        request: {
          id: request.id,
          recipientUserId: user.id,
          recipientUsername: user.displayName,
          status: request.status,
          conversationId
        }
      });
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
    return response;
  }

  async listConversations(accessToken: string): Promise<ConversationSummary[]> {
    const user = await this.auth.getProfile(accessToken);
    return this.findConversations(user.id);
  }

  async getMessages(
    accessToken: string,
    conversationId: string,
    options: { before?: string; limit: number }
  ): Promise<MessagePage> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireConversation(user.id, conversationId);
    // Loading the newest page means the user has seen the conversation.
    if (!options.before) await markRead(this.pool, user.id, conversationId);
    const result = await this.pool.query<MessageRow>(
      `SELECT id, conversation_id, sender_user_id, body, kind, voice_duration_ms, system_code, system_args, created_at
       FROM messages
       WHERE conversation_id = $1
         AND ($2::uuid IS NULL OR (created_at, id) < (
           SELECT created_at, id FROM messages WHERE id = $2 AND conversation_id = $1
         ))
       ORDER BY created_at DESC, id DESC
       LIMIT $3`,
      [conversationId, options.before ?? null, options.limit + 1]
    );
    const hasMore = result.rows.length > options.limit;
    const page = result.rows.slice(0, options.limit).reverse().map(toChatMessage);
    return { messages: page, nextBefore: hasMore ? page[0]!.id : null };
  }

  async sendMessage(accessToken: string, conversationId: string, body: string): Promise<ChatMessage> {
    const user = await this.auth.getProfile(accessToken);
    const recipientUserId = await this.requireConversation(user.id, conversationId);
    const result = await this.pool.query<MessageRow>(
      `WITH inserted AS (
         INSERT INTO messages (conversation_id, sender_user_id, body)
         VALUES ($1, $2, $3)
         RETURNING id, conversation_id, sender_user_id, body, kind, voice_duration_ms, created_at
       ), touched AS (
         UPDATE conversations SET last_message_at = (SELECT created_at FROM inserted)
         WHERE id = $1
       )
       SELECT * FROM inserted`,
      [conversationId, user.id, body]
    );
    const message = toChatMessage(result.rows[0]!);
    this.realtimeEvents?.publishMessageCreated({
      recipientUserId,
      senderUsername: user.displayName,
      message
    });
    return message;
  }

  async sendVoiceMessage(
    accessToken: string,
    conversationId: string,
    audio: Buffer,
    durationMs: number
  ): Promise<ChatMessage> {
    const user = await this.auth.getProfile(accessToken);
    const recipientUserId = await this.requireConversation(user.id, conversationId);
    const file = await this.voiceStore.save(audio);
    try {
      const result = await this.pool.query<MessageRow>(
        `WITH inserted AS (
           INSERT INTO messages (conversation_id, sender_user_id, body, kind, voice_file, voice_duration_ms)
           VALUES ($1, $2, $3, 'voice', $4, $5)
           RETURNING id, conversation_id, sender_user_id, body, kind, voice_duration_ms, created_at
         ), touched AS (
           UPDATE conversations SET last_message_at = (SELECT created_at FROM inserted)
           WHERE id = $1
         )
         SELECT * FROM inserted`,
        [conversationId, user.id, VOICE_MESSAGE_LABEL, file, durationMs]
      );
      const message = toChatMessage(result.rows[0]!);
      this.realtimeEvents?.publishMessageCreated({ recipientUserId, senderUsername: user.displayName, message });
      return message;
    } catch (error) {
      await this.voiceStore.remove(file);
      throw error;
    }
  }

  async getVoice(accessToken: string, messageId: string): Promise<Buffer | null> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<{ conversation_id: string; voice_file: string }>(
      `SELECT m.conversation_id, m.voice_file FROM messages m
       JOIN conversations c ON c.id = m.conversation_id
       WHERE m.id = $1 AND m.voice_file IS NOT NULL AND $2 IN (c.user_low_id, c.user_high_id)`,
      [messageId, user.id]
    );
    const row = result.rows[0];
    if (!row) return null;
    await this.requireConversation(user.id, row.conversation_id);
    return this.voiceStore.read(row.voice_file);
  }

  async markConversationRead(accessToken: string, conversationId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireConversation(user.id, conversationId);
    await markRead(this.pool, user.id, conversationId);
  }

  async blockUser(accessToken: string, userId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    if (user.id === userId) throw new InvalidTargetError("Cannot block yourself");
    const client = await this.pool.connect();
    try {
      await client.query("BEGIN");
      await client.query(
        `INSERT INTO user_blocks (blocker_user_id, blocked_user_id)
         VALUES ($1, $2)
         ON CONFLICT DO NOTHING`,
        [user.id, userId]
      );
      await client.query(
        `UPDATE message_requests
         SET status = 'cancelled', responded_at = now()
         WHERE status = 'pending'
           AND ((sender_user_id = $1 AND recipient_user_id = $2)
             OR (sender_user_id = $2 AND recipient_user_id = $1))`,
        [user.id, userId]
      );
      await client.query("COMMIT");
    } catch (error) {
      await client.query("ROLLBACK");
      throw mapForeignKeyError(error);
    } finally {
      client.release();
    }
  }

  async listBlockedUsers(accessToken: string): Promise<ChatUser[]> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<ChatUser>(
      `SELECT p.user_id AS id, COALESCE(p.nickname, p.username) AS username
       FROM user_blocks b
       JOIN profiles p ON p.user_id = b.blocked_user_id
       WHERE b.blocker_user_id = $1
       ORDER BY b.created_at DESC`,
      [user.id]
    );
    return result.rows;
  }

  async unblockUser(accessToken: string, userId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    await this.pool.query(
      "DELETE FROM user_blocks WHERE blocker_user_id = $1 AND blocked_user_id = $2",
      [user.id, userId]
    );
  }

  async reportUser(accessToken: string, input: ReportInput): Promise<{ id: string }> {
    const user = await this.auth.getProfile(accessToken);
    if (user.id === input.userId) throw new InvalidTargetError("Cannot report yourself");
    if (input.conversationId) {
      const member = await this.pool.query(
        `SELECT 1 FROM conversations
         WHERE id = $1
           AND LEAST($2::uuid, $3::uuid) = user_low_id
           AND GREATEST($2::uuid, $3::uuid) = user_high_id`,
        [input.conversationId, user.id, input.userId]
      );
      if (member.rows.length === 0) throw new NotFoundError("Conversation not found");
    }
    try {
      const result = await this.pool.query<{ id: string }>(
        `INSERT INTO user_reports (reporter_user_id, reported_user_id, conversation_id, reason, details, context)
         VALUES ($1, $2, $3, $4, $5, $6)
         RETURNING id`,
        [user.id, input.userId, input.conversationId ?? null, input.reason, input.details ?? null,
          input.context ?? (input.conversationId ? "chat" : null)]
      );
      return { id: result.rows[0]!.id };
    } catch (error) {
      throw mapForeignKeyError(error);
    }
  }

  private async requireConversation(userId: string, conversationId: string): Promise<string> {
    return requireConversationPartner(this.pool, userId, conversationId);
  }

  private async findConversations(userId: string, conversationId?: string): Promise<ConversationSummary[]> {
    const otherId = "CASE WHEN c.user_low_id = $1 THEN c.user_high_id ELSE c.user_low_id END";
    const result = await this.pool.query<ConversationRow>(
      `SELECT c.id, c.created_at, other.user_id AS other_id, COALESCE(other.nickname, other.username) AS other_username,
              m.id AS message_id, m.sender_user_id AS message_sender_user_id,
              m.body AS message_body, m.kind AS message_kind, m.voice_duration_ms AS message_voice_duration_ms,
              m.system_code AS message_system_code, m.system_args AS message_system_args,
              m.created_at AS message_created_at,
              (SELECT count(*)::int FROM messages unread
               WHERE unread.conversation_id = c.id
                 AND unread.sender_user_id <> $1
                 AND unread.kind <> 'system'
                 AND unread.created_at > COALESCE(
                   (SELECT last_read_at FROM conversation_reads r
                    WHERE r.conversation_id = c.id AND r.user_id = $1),
                   '-infinity'::timestamptz
                 )) AS unread_count
       FROM conversations c
       JOIN profiles other ON other.user_id = ${otherId}
       LEFT JOIN LATERAL (
         SELECT id, sender_user_id, body, kind, voice_duration_ms, system_code, system_args, created_at
         FROM messages
         WHERE conversation_id = c.id
         ORDER BY created_at DESC, id DESC
         LIMIT 1
       ) m ON true
       WHERE $1 IN (c.user_low_id, c.user_high_id)
         AND ($2::uuid IS NULL OR c.id = $2)
         AND ${noBlockBetween(otherId)}
       ORDER BY COALESCE(c.last_message_at, c.created_at) DESC
       LIMIT 100`,
      [userId, conversationId ?? null]
    );
    return result.rows.map((row) => ({
      id: row.id,
      otherUser: { id: row.other_id, username: row.other_username },
      createdAt: row.created_at.toISOString(),
      lastMessage: row.message_id
        ? {
            id: row.message_id,
            conversationId: row.id,
            senderUserId: row.message_sender_user_id!,
            body: row.message_body!,
            kind: row.message_kind!,
            voiceDurationMs: row.message_voice_duration_ms,
            systemCode: row.message_system_code,
            systemArgs: row.message_system_args,
            createdAt: row.message_created_at!.toISOString()
          }
        : null,
      unreadCount: row.unread_count
    }));
  }
}

/** Returns the other participant's id, or throws if the user may not use this conversation. */
export async function requireConversationPartner(
  pool: Pick<Pool, "query">,
  userId: string,
  conversationId: string
): Promise<string> {
  const result = await pool.query<{ other_id: string; blocked: boolean }>(
    `SELECT other_id, NOT ${noBlockBetween("other_id")} AS blocked
     FROM (
       SELECT CASE WHEN user_low_id = $1 THEN user_high_id ELSE user_low_id END AS other_id
       FROM conversations
       WHERE id = $2 AND $1 IN (user_low_id, user_high_id)
     ) c`,
    [userId, conversationId]
  );
  const conversation = result.rows[0];
  if (!conversation) throw new NotFoundError("Conversation not found");
  if (conversation.blocked) throw new BlockedError("Conversation is blocked");
  return conversation.other_id;
}

function toChatMessage(row: MessageRow): ChatMessage {
  return {
    id: row.id,
    conversationId: row.conversation_id,
    senderUserId: row.sender_user_id,
    body: row.body,
    kind: row.kind,
    voiceDurationMs: row.voice_duration_ms,
    systemCode: row.system_code ?? null,
    systemArgs: row.system_args ?? null,
    createdAt: row.created_at.toISOString()
  };
}

async function markRead(pool: Pick<Pool, "query">, userId: string, conversationId: string): Promise<void> {
  await pool.query(
    `INSERT INTO conversation_reads (conversation_id, user_id)
     VALUES ($1, $2)
     ON CONFLICT (conversation_id, user_id) DO UPDATE SET last_read_at = clock_timestamp()`,
    [conversationId, userId]
  );
}

function mapForeignKeyError(error: unknown): unknown {
  return error instanceof DatabaseError && error.code === "23503"
    ? new NotFoundError("User not found")
    : error;
}
