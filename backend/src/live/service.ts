import { createHmac } from "node:crypto";
import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { NotJamMemberError } from "../jams/types.js";
import { normalizeChannel } from "../radio/service.js";
import { LocationRequiredError } from "../reports/types.js";

/**
 * Live radio: talking like on the phone in a jam group or a radio channel. The audio runs through a
 * self-hosted LiveKit server (SFU: every phone sends its voice once, the server forwards it). This
 * backend only hands out short-lived access tokens and decides who may speak. Nothing is recorded.
 */

/** LIVEKIT_URL / LIVEKIT_API_KEY / LIVEKIT_API_SECRET are not set. */
export class LiveUnavailableError extends Error {}

export interface LiveConfig {
  /** wss://… address the phones connect to. */
  url: string;
  apiKey: string;
  apiSecret: string;
}

export type LiveTarget = { groupId: string } | { channel: string };

export interface LiveAccess {
  url: string;
  token: string;
  room: string;
  /** False for muted or banned drivers: they may only listen. */
  canSpeak: boolean;
  expiresAt: string;
}

/** Same channel in different places is a different room, as with the radio range: about 55 km cells. */
const CELL_DEGREES = 0.5;
const TOKEN_SECONDS = 6 * 60 * 60;

export function liveConfigFromEnv(env: NodeJS.ProcessEnv = process.env): LiveConfig | null {
  const url = env.LIVEKIT_URL?.trim();
  const apiKey = env.LIVEKIT_API_KEY?.trim();
  const apiSecret = env.LIVEKIT_API_SECRET?.trim();
  return url && apiKey && apiSecret ? { url, apiKey, apiSecret } : null;
}

export function channelRoom(channel: string, latitude: number, longitude: number): string {
  const cell = (value: number) => Math.floor(value / CELL_DEGREES);
  return `ch-${encodeURIComponent(channel)}-${cell(latitude)}-${cell(longitude)}`;
}

const base64url = (value: string | Buffer) => Buffer.from(value).toString("base64url");

/** LiveKit access token: a JWT (HS256) with a video grant for one room, microphone only. */
export function createLiveToken(
  config: Pick<LiveConfig, "apiKey" | "apiSecret">,
  input: { identity: string; name: string; room: string; canSpeak: boolean; nowSeconds: number }
): string {
  const header = base64url(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const payload = base64url(JSON.stringify({
    iss: config.apiKey,
    sub: input.identity,
    name: input.name,
    nbf: input.nowSeconds - 10,
    exp: input.nowSeconds + TOKEN_SECONDS,
    video: {
      room: input.room,
      roomJoin: true,
      canSubscribe: true,
      canPublish: input.canSpeak,
      canPublishSources: input.canSpeak ? ["microphone"] : [],
      canPublishData: false,
      canUpdateOwnMetadata: false
    }
  }));
  const signature = createHmac("sha256", config.apiSecret).update(`${header}.${payload}`).digest("base64url");
  return `${header}.${payload}.${signature}`;
}

export class LiveService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: Pick<AuthOperations, "getProfile">,
    private readonly config: LiveConfig | null = liveConfigFromEnv(),
    private readonly now: () => number = Date.now
  ) {}

  get available(): boolean {
    return this.config !== null;
  }

  async access(accessToken: string, target: LiveTarget): Promise<LiveAccess> {
    const user = await this.auth.getProfile(accessToken);
    if (!this.config) throw new LiveUnavailableError("Live radio is not configured");
    const room = "groupId" in target ? await this.groupRoom(user.id, target.groupId) : await this.channelRoomFor(user.id, target.channel);
    const nowMs = this.now();
    const muted = user.mutedUntil !== null && new Date(user.mutedUntil).getTime() > nowMs;
    const canSpeak = !muted;
    return {
      url: this.config.url,
      room,
      canSpeak,
      token: createLiveToken(this.config, {
        identity: user.id,
        name: user.displayName,
        room,
        canSpeak,
        nowSeconds: Math.floor(nowMs / 1000)
      }),
      expiresAt: new Date(nowMs + TOKEN_SECONDS * 1000).toISOString()
    };
  }

  private async groupRoom(userId: string, groupId: string): Promise<string> {
    const member = await this.pool.query(
      "SELECT 1 FROM jam_group_members WHERE group_id = $1 AND user_id = $2 AND left_at IS NULL",
      [groupId, userId]
    );
    if (member.rowCount === 0) throw new NotJamMemberError("Not a member");
    return `jam-${groupId}`;
  }

  private async channelRoomFor(userId: string, channel: string): Promise<string> {
    const normalized = normalizeChannel(channel);
    const position = await this.pool.query<{ latitude: number; longitude: number }>(
      `SELECT ST_Y(position::geometry) AS latitude, ST_X(position::geometry) AS longitude
       FROM current_driver_locations WHERE user_id = $1 AND updated_at > now() - interval '10 minutes'`,
      [userId]
    );
    const here = position.rows[0];
    if (!here) throw new LocationRequiredError("Current location required");
    return channelRoom(normalized, here.latitude, here.longitude);
  }
}
