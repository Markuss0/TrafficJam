import { createHash, randomBytes } from "node:crypto";
import { DatabaseError, type Pool, type PoolClient } from "pg";
import { hashPassword, verifyPassword } from "./password.js";
import { ratingCountsSql } from "../ratings/service.js";
import { ratingBadge } from "../ratings/rules.js";
import {
  type AuthOperations,
  type AuthResult,
  type LoginInput,
  type RegisterInput,
  type AuthenticatedUser,
  type UpdateProfileInput,
  type ProfileImage,
  type DriverLocationInput,
  type NearbyDriver,
  type MessageRequest,
  AccountBannedError,
  InvalidCredentialsError,
  ProfileConflictError,
  PendingMessageRequestError,
  DriverNotAvailableError,
  ChatRequestsDisabledError,
  RegistrationConflictError,
  UnauthorizedError,
  type VehicleType
} from "./types.js";
import type { RealtimeEventBus } from "../realtime/events.js";

const SLOW_SPEED_METERS_PER_SECOND = 10 / 3.6;
const SESSION_DURATION_MS = 30 * 24 * 60 * 60 * 1_000;
const DUMMY_PASSWORD_HASH = `scrypt$v1$16384$8$1$${"00".repeat(16)}$${"00".repeat(64)}`;

interface UserRow {
  id: string;
  email: string;
  password_hash: string;
  username: string;
  nickname: string | null;
  spoken_languages: string[];
  vehicle_type: VehicleType;
  visibility_enabled: boolean;
  nearby_radius_meters: number;
  chat_requests_enabled: boolean;
  car: string | null;
  plate_district: string | null;
  status_text: string | null;
  muted_until: Date | null;
  banned_at: Date | null;
}

const PROFILE_COLUMNS = `p.username, p.nickname, p.spoken_languages, p.vehicle_type, p.visibility_enabled, p.nearby_radius_meters,
  p.chat_requests_enabled, p.car, p.plate_district, p.status_text,
  (SELECT mu.muted_until FROM users mu WHERE mu.id = p.user_id) AS muted_until,
  (SELECT bu.banned_at FROM users bu WHERE bu.id = p.user_id) AS banned_at`;

export class AuthService implements AuthOperations {
  constructor(
    private readonly pool: Pool,
    private readonly realtimeEvents?: RealtimeEventBus
  ) {}

  async register(input: RegisterInput): Promise<AuthResult> {
    const email = normalizeEmail(input.email);
    const username = input.username.trim();
    const passwordHash = await hashPassword(input.password);
    const client = await this.pool.connect();

    try {
      await client.query("BEGIN");
      const userResult = await client.query<{ id: string; email: string }>(
        `INSERT INTO users (email, password_hash, age_confirmed_at)
         VALUES ($1, $2, now())
         RETURNING id, email`,
        [email, passwordHash]
      );
      const user = userResult.rows[0];
      if (!user) throw new Error("User insert returned no row");

      const profileResult = await client.query<Omit<UserRow, "id" | "email" | "password_hash">>(
        `INSERT INTO profiles AS p (user_id, username, vehicle_type)
         VALUES ($1, $2, $3)
         RETURNING ${PROFILE_COLUMNS}`,
        [user.id, username, input.vehicleType ?? "car"]
      );
      const profile = profileResult.rows[0];
      if (!profile) throw new Error("Profile insert returned no row");

      const session = await createSession(client, user.id);
      await client.query("COMMIT");

      return {
        user: toAuthenticatedUser({ ...profile, id: user.id, email: user.email, password_hash: "" }),
        ...session
      };
    } catch (error) {
      await client.query("ROLLBACK");
      if (error instanceof DatabaseError && error.code === "23505") {
        const field = error.constraint === "users_email_case_insensitive_unique"
          ? "email"
          : "username";
        throw new RegistrationConflictError(field);
      }
      throw error;
    } finally {
      client.release();
    }
  }

  async login(input: LoginInput): Promise<AuthResult> {
    const result = await this.pool.query<UserRow>(
      `SELECT u.id, u.email, u.password_hash, ${PROFILE_COLUMNS}
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       WHERE lower(u.email) = lower($1)`,
      [normalizeEmail(input.email)]
    );
    const user = result.rows[0];
    const passwordMatches = await verifyPassword(
      input.password,
      user?.password_hash ?? DUMMY_PASSWORD_HASH
    );

    if (!user || !passwordMatches) {
      throw new InvalidCredentialsError("Invalid email or password");
    }
    if (user.banned_at) throw new AccountBannedError("Account banned");

    const session = await createSession(this.pool, user.id);
    return { user: toAuthenticatedUser(user), ...session };
  }

  async getProfile(accessToken: string): Promise<AuthenticatedUser> {
    return this.findActiveUser(accessToken);
  }

  async updateProfile(accessToken: string, input: UpdateProfileInput): Promise<AuthenticatedUser> {
    const user = await this.findActiveUser(accessToken);

    try {
      const result = await this.pool.query<UserRow>(
        `UPDATE profiles p
         SET username = COALESCE($2, p.username),
             visibility_enabled = COALESCE($3, p.visibility_enabled),
             nearby_radius_meters = COALESCE($4, p.nearby_radius_meters),
             chat_requests_enabled = COALESCE($5, p.chat_requests_enabled),
             car = CASE WHEN $6::boolean THEN $7 ELSE p.car END,
             plate_district = CASE WHEN $8::boolean THEN $9 ELSE p.plate_district END,
             status_text = CASE WHEN $10::boolean THEN $11 ELSE p.status_text END,
             nickname = CASE WHEN $12::boolean THEN $13 ELSE p.nickname END,
             spoken_languages = COALESCE($14::varchar(2)[], p.spoken_languages),
             vehicle_type = COALESCE($15, p.vehicle_type),
             updated_at = now()
         FROM users u
         WHERE p.user_id = $1 AND u.id = p.user_id
         RETURNING u.id, u.email, '' AS password_hash, ${PROFILE_COLUMNS}`,
        [
          user.id, input.username ?? null, input.visibilityEnabled ?? null,
          input.nearbyRadiusMeters ?? null, input.chatRequestsEnabled ?? null,
          input.car !== undefined, input.car ?? null,
          input.plateDistrict !== undefined, input.plateDistrict ?? null,
          input.statusText !== undefined, input.statusText ?? null,
          input.nickname !== undefined, input.nickname ?? null,
          input.spokenLanguages ?? null,
          input.vehicleType ?? null
        ]
      );
      const updated = result.rows[0];
      if (!updated) throw new UnauthorizedError("Invalid or expired access token");
      return toAuthenticatedUser(updated);
    } catch (error) {
      if (error instanceof DatabaseError && error.code === "23505") {
        throw new ProfileConflictError("Username already in use");
      }
      throw error;
    }
  }

  async logout(accessToken: string): Promise<void> {
    await this.pool.query(
      `UPDATE auth_sessions
       SET revoked_at = now()
       WHERE token_hash = $1 AND revoked_at IS NULL`,
      [hashAccessToken(accessToken)]
    );
  }

  async getProfileImage(accessToken: string): Promise<ProfileImage | null> {
    const user = await this.findActiveUser(accessToken);
    const result = await this.pool.query<{ profile_image: Buffer; profile_image_mime_type: string }>(
      `SELECT profile_image, profile_image_mime_type
       FROM profiles
       WHERE user_id = $1 AND profile_image IS NOT NULL`,
      [user.id]
    );
    const image = result.rows[0];
    return image ? { data: image.profile_image, mimeType: image.profile_image_mime_type } : null;
  }

  async updateProfileImage(accessToken: string, image: ProfileImage): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    await this.pool.query(
      `UPDATE profiles
       SET profile_image = $2, profile_image_mime_type = $3, updated_at = now()
       WHERE user_id = $1`,
      [user.id, image.data, image.mimeType]
    );
  }

  async deleteProfileImage(accessToken: string): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    await this.pool.query(
      `UPDATE profiles
       SET profile_image = NULL, profile_image_mime_type = NULL, updated_at = now()
       WHERE user_id = $1`,
      [user.id]
    );
  }

  async updateLocation(accessToken: string, input: DriverLocationInput): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    if (!user.visibilityEnabled) {
      await this.pool.query("DELETE FROM current_driver_locations WHERE user_id = $1", [user.id]);
      return;
    }
    await this.pool.query(
      `INSERT INTO current_driver_locations (
         user_id, position, accuracy_meters, speed_meters_per_second,
         bearing_degrees, motion_state, measured_at, updated_at, slow_since
       ) VALUES (
         $1, ST_SetSRID(ST_MakePoint($2, $3), 4326)::geography, $4, $5, $6, $7, $8, now(),
         CASE WHEN $9::boolean THEN now() END
       )
       ON CONFLICT (user_id) DO UPDATE SET
         position = EXCLUDED.position,
         accuracy_meters = EXCLUDED.accuracy_meters,
         speed_meters_per_second = EXCLUDED.speed_meters_per_second,
         bearing_degrees = EXCLUDED.bearing_degrees,
         motion_state = EXCLUDED.motion_state,
         measured_at = EXCLUDED.measured_at,
         updated_at = now(),
         slow_since = CASE WHEN $9::boolean
           THEN COALESCE(current_driver_locations.slow_since, now()) END`,
      [
        user.id, input.longitude, input.latitude, input.accuracyMeters,
        input.speedMetersPerSecond ?? null,
        input.accuracyMeters <= 25 ? input.bearingDegrees ?? null : null,
        input.motionState, input.measuredAt,
        // Slower than 10 km/h counts as "in a jam" for the jam group detection.
        input.motionState === "stationary" || (input.speedMetersPerSecond ?? Infinity) < SLOW_SPEED_METERS_PER_SECOND
      ]
    );
  }

  async deleteLocation(accessToken: string): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    await this.pool.query("DELETE FROM current_driver_locations WHERE user_id = $1", [user.id]);
  }

  async getNearbyDrivers(accessToken: string): Promise<NearbyDriver[]> {
    const user = await this.findActiveUser(accessToken);
    if (!user.visibilityEnabled) return [];

    const result = await this.pool.query<{
      id: string;
      username: string;
      latitude: number;
      longitude: number;
      approximate_distance_meters: number;
      bearing_degrees: number | null;
      motion_state: "stationary" | "driving";
      online: boolean;
      chat_requests_enabled: boolean;
      car: string | null;
      plate_district: string | null;
      status_text: string | null;
      spoken_languages: string[];
      vehicle_type: VehicleType;
      updated_at: Date;
      rating_counts: { up: number; total: number };
      banned: boolean;
    }>(
      `SELECT p.user_id AS id,
              COALESCE(p.nickname, p.username) AS username,
              ST_Y(ST_SnapToGrid(
                l.position::geometry,
                CASE WHEN l.accuracy_meters > 50 THEN 0.0015 ELSE 0.0005 END
              ))::float8 AS latitude,
              ST_X(ST_SnapToGrid(
                l.position::geometry,
                CASE WHEN l.accuracy_meters > 50 THEN 0.0015 ELSE 0.0005 END
              ))::float8 AS longitude,
              (round(
                ST_Distance(own.position, l.position) /
                CASE WHEN l.accuracy_meters > 50 THEN 100.0 ELSE 50.0 END
              ) * CASE WHEN l.accuracy_meters > 50 THEN 100 ELSE 50 END)::int
                AS approximate_distance_meters,
              l.bearing_degrees::float8 AS bearing_degrees,
              l.motion_state,
              l.updated_at >= now() - interval '90 seconds' AS online,
              p.chat_requests_enabled, p.car, p.plate_district, p.status_text, p.spoken_languages, p.vehicle_type,
              l.updated_at,
              ${ratingCountsSql("p.user_id")} AS rating_counts,
              (SELECT banned_at IS NOT NULL FROM users WHERE id = p.user_id) AS banned
       FROM current_driver_locations own
       JOIN profiles own_profile ON own_profile.user_id = own.user_id
       JOIN current_driver_locations l ON l.user_id <> own.user_id
       JOIN profiles p ON p.user_id = l.user_id
       WHERE own.user_id = $1
         AND own.updated_at >= now() - interval '90 seconds'
         AND p.visibility_enabled = true
         -- Recently seen drivers stay listed as offline for a few minutes.
         AND l.updated_at >= now() - interval '10 minutes'
         AND NOT EXISTS (
           SELECT 1 FROM user_blocks b
           WHERE (b.blocker_user_id = own.user_id AND b.blocked_user_id = l.user_id)
              OR (b.blocker_user_id = l.user_id AND b.blocked_user_id = own.user_id)
         )
         AND ST_DWithin(own.position, l.position, own_profile.nearby_radius_meters)
         AND (
           own.motion_state <> 'driving'
           OR l.motion_state <> 'driving'
           OR own.bearing_degrees IS NULL
           OR l.bearing_degrees IS NULL
           OR LEAST(
             abs(own.bearing_degrees - l.bearing_degrees),
             360 - abs(own.bearing_degrees - l.bearing_degrees)
           ) < 120
         )
       ORDER BY ST_Distance(own.position, l.position)
       LIMIT 100`,
      [user.id]
    );

    return result.rows.map((row) => ({
      id: row.id,
      username: row.username,
      latitude: row.latitude,
      longitude: row.longitude,
      approximateDistanceMeters: Math.max(50, row.approximate_distance_meters),
      bearingDegrees: row.bearing_degrees,
      motionState: row.motion_state,
      online: row.online,
      chatRequestsEnabled: row.chat_requests_enabled,
      car: row.car,
      plateDistrict: row.plate_district,
      statusText: row.status_text,
      spokenLanguages: row.spoken_languages ?? [],
      vehicleType: row.vehicle_type ?? "car",
      updatedAt: row.updated_at.toISOString(),
      ratingBadge: ratingBadge(row.rating_counts?.up ?? 0, row.rating_counts?.total ?? 0, row.banned ?? false)
    }));
  }

  async sendMessageRequest(accessToken: string, recipientUserId: string): Promise<MessageRequest> {
    const user = await this.findActiveUser(accessToken);
    if (user.id === recipientUserId) throw new DriverNotAvailableError("Cannot request yourself");
    try {
      const result = await this.pool.query<{
        id: string;
        recipient_user_id: string;
        status: "pending";
        created_at: Date;
      }>(
        `INSERT INTO message_requests (sender_user_id, recipient_user_id)
         SELECT $1, target.user_id
         FROM current_driver_locations own
         JOIN profiles own_profile ON own_profile.user_id = own.user_id
         JOIN current_driver_locations target ON target.user_id = $2
         JOIN profiles target_profile ON target_profile.user_id = target.user_id
         WHERE own.user_id = $1
           AND own.updated_at >= now() - interval '90 seconds'
           AND target.updated_at >= now() - interval '90 seconds'
           AND target_profile.visibility_enabled = true
           AND target_profile.chat_requests_enabled = true
           AND NOT EXISTS (
             SELECT 1 FROM user_blocks b
             WHERE (b.blocker_user_id = own.user_id AND b.blocked_user_id = target.user_id)
                OR (b.blocker_user_id = target.user_id AND b.blocked_user_id = own.user_id)
           )
           AND ST_DWithin(own.position, target.position, own_profile.nearby_radius_meters)
           AND (
             own.motion_state <> 'driving'
             OR target.motion_state <> 'driving'
             OR own.bearing_degrees IS NULL
             OR target.bearing_degrees IS NULL
             OR LEAST(
               abs(own.bearing_degrees - target.bearing_degrees),
               360 - abs(own.bearing_degrees - target.bearing_degrees)
             ) < 120
           )
         RETURNING id, recipient_user_id, status, created_at`,
        [user.id, recipientUserId]
      );
      const request = result.rows[0];
      if (!request) {
        const target = await this.pool.query<{ chat_requests_enabled: boolean }>(
          "SELECT chat_requests_enabled FROM profiles WHERE user_id = $1",
          [recipientUserId]
        );
        if (target.rows[0]?.chat_requests_enabled === false) {
          throw new ChatRequestsDisabledError("Driver does not accept chat requests");
        }
        throw new DriverNotAvailableError("Driver is no longer nearby");
      }
      const createdRequest: MessageRequest = {
        id: request.id,
        recipientUserId: request.recipient_user_id,
        status: request.status,
        createdAt: request.created_at.toISOString()
      };
      this.realtimeEvents?.publishMessageRequestCreated({
        recipientUserId,
        request: {
          id: createdRequest.id,
          senderUserId: user.id,
          senderUsername: user.displayName,
          status: createdRequest.status,
          createdAt: createdRequest.createdAt
        }
      });
      return createdRequest;
    } catch (error) {
      if (error instanceof DatabaseError && error.code === "23505") {
        throw new PendingMessageRequestError("Pending request already exists");
      }
      throw error;
    }
  }

  async registerPushToken(
    accessToken: string,
    token: string,
    platform: "android" | "ios"
  ): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    await this.pool.query(
      `INSERT INTO device_push_tokens (user_id, token, platform)
       VALUES ($1, $2, $3)
       ON CONFLICT (token) DO UPDATE SET
         user_id = EXCLUDED.user_id,
         platform = EXCLUDED.platform,
         last_seen_at = now()`,
      [user.id, token, platform]
    );
  }

  async deletePushToken(accessToken: string, token: string): Promise<void> {
    const user = await this.findActiveUser(accessToken);
    await this.pool.query(
      "DELETE FROM device_push_tokens WHERE user_id = $1 AND token = $2",
      [user.id, token]
    );
  }

  private async findActiveUser(accessToken: string): Promise<AuthenticatedUser> {
    const result = await this.pool.query<UserRow>(
      `SELECT u.id, u.email, u.password_hash, ${PROFILE_COLUMNS}
       FROM auth_sessions s
       JOIN users u ON u.id = s.user_id
       JOIN profiles p ON p.user_id = u.id
       WHERE s.token_hash = $1
         AND s.revoked_at IS NULL
         AND s.expires_at > now()`,
      [hashAccessToken(accessToken)]
    );
    const user = result.rows[0];
    if (!user || user.banned_at) throw new UnauthorizedError("Invalid or expired access token");
    return toAuthenticatedUser(user);
  }
}

async function createSession(client: Pick<PoolClient, "query">, userId: string): Promise<Pick<AuthResult, "accessToken" | "expiresAt">> {
  const accessToken = randomBytes(32).toString("base64url");
  const tokenHash = hashAccessToken(accessToken);
  const expiresAt = new Date(Date.now() + SESSION_DURATION_MS);

  await client.query(
    "INSERT INTO auth_sessions (user_id, token_hash, expires_at) VALUES ($1, $2, $3)",
    [userId, tokenHash, expiresAt]
  );

  return { accessToken, expiresAt: expiresAt.toISOString() };
}

function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

function hashAccessToken(accessToken: string): string {
  return createHash("sha256").update(accessToken).digest("hex");
}

function toAuthenticatedUser(user: UserRow): AuthenticatedUser {
  return {
    id: user.id,
    email: user.email,
    username: user.username,
    nickname: user.nickname,
    displayName: user.nickname ?? user.username,
    spokenLanguages: user.spoken_languages ?? [],
    vehicleType: user.vehicle_type ?? "car",
    visibilityEnabled: user.visibility_enabled,
    nearbyRadiusMeters: user.nearby_radius_meters,
    chatRequestsEnabled: user.chat_requests_enabled,
    car: user.car,
    plateDistrict: user.plate_district,
    statusText: user.status_text,
    mutedUntil: user.muted_until && user.muted_until > new Date() ? user.muted_until.toISOString() : null
  };
}
