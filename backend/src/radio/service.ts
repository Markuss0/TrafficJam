import { randomUUID } from "node:crypto";
import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { NotJamMemberError } from "../jams/types.js";
import { RateLimitExceededError } from "../rate-limit.js";
import type { RealtimeEventBus } from "../realtime/events.js";

/** Channel 9 is the emergency channel, as on CB radio. */
export const EMERGENCY_CHANNEL = "9";
/** Channel numbers 1 to 9999 or a name of 2 to 30 characters. */
const MAX_CHANNEL_NUMBER = 9_999;
/** Simple filter for channel names; kept short on purpose. */
const BLOCKED_NAME_PARTS = ["fick", "fuck", "hure", "nazi", "hitler", "wichs", "fotze", "nigg", "kurac", "picka", "orospu", "siktir", "kurwa", "cazzo", "putain"];
/** Default and allowed radio range per user; a message arrives only within both users' ranges. */
export const DEFAULT_RANGE_KM = 30;
export const MIN_RANGE_KM = 1;
export const MAX_RANGE_KM = 50;
export const MAX_TRANSMISSION_MS = 20_000;
/** Drivers whose position is older than this count as gone. */
const RECENT_DRIVER = "10 minutes";
/** Per user: at most this many transmissions per minute and per ten minutes. */
const LIMITS = [{ count: 5, windowMs: 60_000 }, { count: 30, windowMs: 10 * 60_000 }];
/** Per user: channel changes (opening new channels) per ten minutes. */
const CHANNEL_CHANGE_LIMIT = { count: 20, windowMs: 10 * 60_000 };

export class InvalidChannelError extends Error {}

/**
 * Cleans a channel: a number 1-9999 ("007" becomes "7") or a name with 2-30 characters,
 * lower case, single spaces, no control characters. Throws InvalidChannelError otherwise.
 */
export function normalizeChannel(value: unknown): string {
  if (typeof value === "number") value = String(value);
  if (typeof value !== "string") throw new InvalidChannelError("channel must be a number or a name");
  const text = value.replace(/[\p{Cc}\p{Cf}]/gu, "").replace(/\s+/g, " ").trim().toLowerCase();
  if (/^\d+$/.test(text)) {
    const number = Number(text);
    if (number < 1 || number > MAX_CHANNEL_NUMBER) throw new InvalidChannelError("channel number must be 1 to 9999");
    return String(number);
  }
  const length = [...text].length;
  if (length < 2 || length > 30) throw new InvalidChannelError("channel name must have 2 to 30 characters");
  const compact = text.normalize("NFD").replace(/\p{M}/gu, "").replace(/[^\p{L}\p{N}]/gu, "");
  if (BLOCKED_NAME_PARTS.some((part) => compact.includes(part))) throw new InvalidChannelError("channel name not allowed");
  return text;
}

export type RadioTarget = { channel: string } | { groupId: string };

export interface RadioStatus {
  channel: string | null;
  listeners: number;
  rangeKm: number;
}

export interface ActiveChannel {
  channel: string;
  listeners: number;
}

export interface RadioTransmission {
  id: string;
  /** Free channel, or null for a jam group's own channel. */
  channel: string | null;
  groupId: string | null;
  senderUserId: string;
  senderName: string;
  durationMs: number;
  audio: Buffer;
}

export class RadioService {
  /** Selected channel per user. Kept in memory only; nothing about radio is stored. */
  private readonly channels = new Map<string, string>();
  private readonly sent = new Map<string, number[]>();
  private readonly channelChanges = new Map<string, number[]>();
  /** Range per user in km for this server run (default 30 km). */
  private readonly ranges = new Map<string, number>();

  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus
  ) {}

  /**
   * Tunes in (normalized channel) or switches the radio off (null); returns how many others listen nearby.
   * Channels exist only while somebody is tuned in; the same channel elsewhere is separate (range).
   */
  async setChannel(accessToken: string, channel: string | null, rangeKm?: number): Promise<RadioStatus> {
    const user = await this.auth.getProfile(accessToken);
    if (rangeKm !== undefined) this.ranges.set(user.id, rangeKm);
    if (channel === null) {
      this.channels.delete(user.id);
    } else if (this.channels.get(user.id) !== channel) {
      this.checkWindowLimit(this.channelChanges, user.id, [CHANNEL_CHANGE_LIMIT]);
      this.channels.set(user.id, channel);
    }
    return this.status(user.id);
  }

  async getStatus(accessToken: string): Promise<RadioStatus> {
    const user = await this.auth.getProfile(accessToken);
    return this.status(user.id);
  }

  /** Channels with listeners in range, most listeners first (the own channel included). */
  async listActiveChannels(accessToken: string): Promise<ActiveChannel[]> {
    const user = await this.auth.getProfile(accessToken);
    const tuned = [...this.channels.keys()].filter((id) => id !== user.id);
    const nearby = new Set(await this.driversInRange(user.id, tuned));
    const counts = new Map<string, number>();
    for (const [id, channel] of this.channels) {
      if (id === user.id || nearby.has(id)) counts.set(channel, (counts.get(channel) ?? 0) + (id === user.id ? 0 : 1));
    }
    return [...counts]
      .map(([channel, listeners]) => ({ channel, listeners }))
      .sort((a, b) => b.listeners - a.listeners || a.channel.localeCompare(b.channel))
      .slice(0, 30);
  }

  /** Sends a short spoken message live to the listeners; the audio is never stored. */
  async transmit(accessToken: string, target: RadioTarget, audio: Buffer, durationMs: number): Promise<{ listeners: number }> {
    const user = await this.auth.getProfile(accessToken);
    this.checkWindowLimit(this.sent, user.id, LIMITS);
    let recipients: string[];
    let channel: string | null = null;
    let groupId: string | null = null;
    if ("channel" in target) {
      channel = target.channel;
      // Talking on a channel also tunes in, so answers come back.
      if (this.channels.get(user.id) !== channel) {
        this.checkWindowLimit(this.channelChanges, user.id, [CHANNEL_CHANGE_LIMIT]);
        this.channels.set(user.id, channel);
      }
      recipients = await this.channelListeners(user.id, channel);
    } else {
      groupId = target.groupId;
      recipients = await this.groupListeners(user.id, groupId);
    }
    if (recipients.length > 0) {
      this.realtimeEvents?.publishRadioTransmission({
        recipientUserIds: recipients,
        transmission: {
          id: randomUUID(), channel, groupId, senderUserId: user.id, senderName: user.displayName, durationMs, audio
        }
      });
    }
    return { listeners: recipients.length };
  }

  private async status(userId: string): Promise<RadioStatus> {
    const channel = this.channels.get(userId) ?? null;
    return {
      channel,
      listeners: channel === null ? 0 : (await this.channelListeners(userId, channel)).length,
      rangeKm: this.rangeKm(userId)
    };
  }

  private rangeKm(userId: string): number {
    return this.ranges.get(userId) ?? DEFAULT_RANGE_KM;
  }

  private async channelListeners(userId: string, channel: string): Promise<string[]> {
    const tuned = [...this.channels].filter(([id, value]) => value === channel && id !== userId).map(([id]) => id);
    return this.driversInRange(userId, tuned);
  }

  /**
   * Those of `candidates` who were seen recently, are not blocked and whose distance lies within
   * both the user's and their own radio range.
   */
  private async driversInRange(userId: string, candidates: string[]): Promise<string[]> {
    if (candidates.length === 0) return [];
    const tuned = candidates;
    const result = await this.pool.query<{ user_id: string; distance_meters: number }>(
      `SELECT l.user_id, ST_Distance(l.position, own.position)::float8 AS distance_meters
       FROM current_driver_locations l
       JOIN current_driver_locations own ON own.user_id = $1 AND own.updated_at >= now() - interval '${RECENT_DRIVER}'
       WHERE l.user_id = ANY($2::uuid[])
         AND l.updated_at >= now() - interval '${RECENT_DRIVER}'
         AND ST_DWithin(l.position, own.position, $3)
         AND ${noBlockBetween("l.user_id")}`,
      [userId, tuned, MAX_RANGE_KM * 1_000]
    );
    const ownRange = this.rangeKm(userId);
    return result.rows
      .filter((row) => (row.distance_meters ?? 0) <= Math.min(ownRange, this.rangeKm(row.user_id)) * 1_000)
      .map((row) => row.user_id);
  }

  private async groupListeners(userId: string, groupId: string): Promise<string[]> {
    const members = await this.pool.query<{ user_id: string }>(
      `SELECT m.user_id FROM jam_group_members m
       JOIN jam_groups g ON g.id = m.group_id AND g.dissolved_at IS NULL
       WHERE m.group_id = $2 AND m.left_at IS NULL`,
      [userId, groupId]
    );
    if (!members.rows.some((row) => row.user_id === userId)) throw new NotJamMemberError("Not a member");
    const others = members.rows.map((row) => row.user_id).filter((id) => id !== userId);
    if (others.length === 0) return [];
    const visible = await this.pool.query<{ user_id: string }>(
      `SELECT u.id AS user_id FROM users u WHERE u.id = ANY($2::uuid[]) AND ${noBlockBetween("u.id")}`,
      [userId, others]
    );
    return visible.rows.map((row) => row.user_id);
  }

  private checkWindowLimit(
    store: Map<string, number[]>,
    userId: string,
    limits: Array<{ count: number; windowMs: number }>
  ): void {
    const now = Date.now();
    const recent = (store.get(userId) ?? []).filter((time) => now - time < limits.at(-1)!.windowMs);
    for (const { count, windowMs } of limits) {
      const inWindow = recent.filter((time) => now - time < windowMs);
      if (inWindow.length >= count) throw new RateLimitExceededError(Math.ceil((windowMs - (now - inWindow[0]!)) / 1_000));
    }
    recent.push(now);
    store.set(userId, recent);
  }
}

// $1 is the sending user; `other` is the SQL expression of the other user.
function noBlockBetween(other: string): string {
  return `NOT EXISTS (
    SELECT 1 FROM user_blocks b
    WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = ${other})
       OR (b.blocker_user_id = ${other} AND b.blocked_user_id = $1)
  )`;
}
