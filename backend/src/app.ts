import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import {
  type AuthOperations,
  type LoginInput,
  type RegisterInput,
  type UpdateProfileInput,
  type DriverLocationInput,
  InvalidCredentialsError,
  ProfileConflictError,
  RegistrationConflictError,
  UnauthorizedError,
  PendingMessageRequestError,
  DriverNotAvailableError
} from "./auth/types.js";
import { AuthRateLimiter, RateLimitExceededError } from "./rate-limit.js";

const MAX_BODY_BYTES = 16 * 1024;
const MAX_PROFILE_IMAGE_BYTES = 2 * 1024 * 1024;
const PROFILE_IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface AppDependencies {
  auth?: AuthOperations;
  rateLimiter?: AuthRateLimiter;
}

class RequestError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

export function createApp(dependencies: AppDependencies = {}): Server {
  const appDependencies = {
    ...dependencies,
    rateLimiter: dependencies.rateLimiter ?? new AuthRateLimiter()
  };
  return createServer(async (request, response) => {
    try {
      await routeRequest(request, response, appDependencies);
    } catch (error) {
      if (error instanceof RequestError) {
        sendJson(response, error.status, { error: error.message });
      } else if (error instanceof RateLimitExceededError) {
        response.setHeader("retry-after", error.retryAfterSeconds.toString());
        sendJson(response, 429, {
          error: "Too many requests",
          retryAfterSeconds: error.retryAfterSeconds
        });
      } else if (error instanceof RegistrationConflictError) {
        sendJson(response, 409, {
          error: error.field === "email" ? "Email already in use" : "Username already in use",
          field: error.field
        });
      } else if (error instanceof InvalidCredentialsError) {
        sendJson(response, 401, { error: "Invalid email or password" });
      } else if (error instanceof UnauthorizedError) {
        sendJson(response, 401, { error: "Invalid or expired access token" });
      } else if (error instanceof ProfileConflictError) {
        sendJson(response, 409, { error: "Username already in use" });
      } else if (error instanceof PendingMessageRequestError) {
        sendJson(response, 409, { error: "A pending message request already exists" });
      } else if (error instanceof DriverNotAvailableError) {
        sendJson(response, 409, { error: "Driver is no longer available nearby" });
      } else {
        console.error(error);
        sendJson(response, 500, { error: "Internal server error" });
      }
    }
  });
}

async function routeRequest(
  request: IncomingMessage,
  response: ServerResponse,
  dependencies: AppDependencies
): Promise<void> {
  if (request.method === "GET" && request.url === "/health") {
    sendJson(response, 200, { status: "ok" });
    return;
  }

  if (request.method === "POST" && request.url === "/auth/register") {
    const input = validateRegisterInput(await readJsonBody(request));
    dependencies.rateLimiter?.checkRegistration(clientIdentifier(request));
    sendJson(response, 201, await requireAuthService(dependencies).register(input), true);
    return;
  }

  if (request.method === "POST" && request.url === "/auth/login") {
    const input = validateLoginInput(await readJsonBody(request));
    const rateLimiter = dependencies.rateLimiter;
    rateLimiter?.checkLogin(clientIdentifier(request), input.email);
    try {
      const result = await requireAuthService(dependencies).login(input);
      rateLimiter?.resetLoginFailures(input.email);
      sendJson(response, 200, result, true);
    } catch (error) {
      if (error instanceof InvalidCredentialsError) rateLimiter?.recordLoginFailure(input.email);
      throw error;
    }
    return;
  }

  if (request.method === "GET" && request.url === "/me") {
    const token = requireAccessToken(request);
    sendJson(response, 200, { user: await requireAuthService(dependencies).getProfile(token) }, true);
    return;
  }

  if (request.method === "GET" && request.url === "/me/profile-image") {
    const token = requireAccessToken(request);
    const image = await requireAuthService(dependencies).getProfileImage(token);
    if (!image) {
      sendJson(response, 404, { error: "Profile image not found" });
      return;
    }
    response.writeHead(200, {
      "content-type": image.mimeType,
      "content-length": image.data.length,
      "cache-control": "private, no-store"
    });
    response.end(image.data);
    return;
  }

  if (request.method === "PUT" && request.url === "/me/profile-image") {
    const token = requireAccessToken(request);
    const mimeType = request.headers["content-type"]?.split(";", 1)[0]?.trim().toLowerCase();
    if (!mimeType || !PROFILE_IMAGE_TYPES.has(mimeType)) {
      throw new RequestError(415, "Profile image must be JPEG, PNG or WebP");
    }
    const data = await readBinaryBody(request, MAX_PROFILE_IMAGE_BYTES);
    if (data.length === 0) throw new RequestError(400, "Profile image must not be empty");
    await requireAuthService(dependencies).updateProfileImage(token, { data, mimeType });
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "DELETE" && request.url === "/me/profile-image") {
    const token = requireAccessToken(request);
    await requireAuthService(dependencies).deleteProfileImage(token);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "PATCH" && request.url === "/me") {
    const token = requireAccessToken(request);
    const input = validateUpdateProfileInput(await readJsonBody(request));
    sendJson(
      response,
      200,
      { user: await requireAuthService(dependencies).updateProfile(token, input) },
      true
    );
    return;
  }

  if (request.method === "PUT" && request.url === "/me/location") {
    const token = requireAccessToken(request);
    const input = validateDriverLocationInput(await readJsonBody(request));
    await requireAuthService(dependencies).updateLocation(token, input);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "DELETE" && request.url === "/me/location") {
    const token = requireAccessToken(request);
    await requireAuthService(dependencies).deleteLocation(token);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "GET" && request.url === "/nearby-drivers") {
    const token = requireAccessToken(request);
    sendJson(
      response,
      200,
      { drivers: await requireAuthService(dependencies).getNearbyDrivers(token) },
      true
    );
    return;
  }

  if (request.method === "POST" && request.url === "/message-requests") {
    const token = requireAccessToken(request);
    const recipientUserId = validateMessageRequestInput(await readJsonBody(request));
    sendJson(
      response,
      201,
      { request: await requireAuthService(dependencies).sendMessageRequest(token, recipientUserId) },
      true
    );
    return;
  }

  if (request.method === "PUT" && request.url === "/me/push-token") {
    const token = requireAccessToken(request);
    const input = validatePushTokenInput(await readJsonBody(request));
    await requireAuthService(dependencies).registerPushToken(token, input.token, input.platform);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "DELETE" && request.url === "/me/push-token") {
    const token = requireAccessToken(request);
    const pushToken = validatePushTokenInput(await readJsonBody(request)).token;
    await requireAuthService(dependencies).deletePushToken(token, pushToken);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.method === "POST" && request.url === "/auth/logout") {
    const token = requireAccessToken(request);
    await requireAuthService(dependencies).logout(token);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  sendJson(response, 404, { error: "Not found" });
}

function clientIdentifier(request: IncomingMessage): string {
  const address = request.socket.remoteAddress ?? "unknown";
  return address.startsWith("::ffff:") ? address.slice(7) : address;
}

function requireAuthService(dependencies: AppDependencies): AuthOperations {
  if (!dependencies.auth) throw new RequestError(503, "Authentication service unavailable");
  return dependencies.auth;
}

async function readJsonBody(request: IncomingMessage): Promise<unknown> {
  let body = "";
  for await (const chunk of request) {
    body += chunk.toString();
    if (Buffer.byteLength(body, "utf8") > MAX_BODY_BYTES) {
      throw new RequestError(413, "Request body too large");
    }
  }

  try {
    return JSON.parse(body);
  } catch {
    throw new RequestError(400, "Request body must be valid JSON");
  }
}

async function readBinaryBody(request: IncomingMessage, maximumBytes: number): Promise<Buffer> {
  const chunks: Buffer[] = [];
  let size = 0;
  for await (const chunk of request) {
    const buffer = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    size += buffer.length;
    if (size > maximumBytes) throw new RequestError(413, "Profile image is too large");
    chunks.push(buffer);
  }
  return Buffer.concat(chunks);
}

function validateRegisterInput(value: unknown): RegisterInput {
  const body = requireObject(value);
  const email = requireEmail(body.email);
  const username = requireString(body.username, "username").trim();
  const password = requirePassword(body.password);

  if (username.length < 3 || username.length > 30) {
    throw new RequestError(400, "Username must contain between 3 and 30 characters");
  }
  return { email, username, password };
}

function validateLoginInput(value: unknown): LoginInput {
  const body = requireObject(value);
  return {
    email: requireEmail(body.email),
    password: requireString(body.password, "password")
  };
}

function validateUpdateProfileInput(value: unknown): UpdateProfileInput {
  const body = requireObject(value);
  const input: UpdateProfileInput = {};

  if (body.username !== undefined) {
    const username = requireString(body.username, "username").trim();
    if (username.length < 3 || username.length > 30) {
      throw new RequestError(400, "Username must contain between 3 and 30 characters");
    }
    input.username = username;
  }

  if (body.visibilityEnabled !== undefined) {
    if (typeof body.visibilityEnabled !== "boolean") {
      throw new RequestError(400, "visibilityEnabled must be a boolean");
    }
    input.visibilityEnabled = body.visibilityEnabled;
  }

  if (body.nearbyRadiusMeters !== undefined) {
    if (body.nearbyRadiusMeters !== 250 &&
        body.nearbyRadiusMeters !== 500 &&
        body.nearbyRadiusMeters !== 1000) {
      throw new RequestError(400, "nearbyRadiusMeters must be 250, 500 or 1000");
    }
    input.nearbyRadiusMeters = body.nearbyRadiusMeters;
  }

  if (input.username === undefined && input.visibilityEnabled === undefined &&
      input.nearbyRadiusMeters === undefined) {
    throw new RequestError(400, "At least one profile field must be provided");
  }
  return input;
}

function validateDriverLocationInput(value: unknown): DriverLocationInput {
  const body = requireObject(value);
  const latitude = requireFiniteNumber(body.latitude, "latitude");
  const longitude = requireFiniteNumber(body.longitude, "longitude");
  const accuracyMeters = requireFiniteNumber(body.accuracyMeters, "accuracyMeters");
  if (latitude < -90 || latitude > 90) throw new RequestError(400, "latitude is invalid");
  if (longitude < -180 || longitude > 180) throw new RequestError(400, "longitude is invalid");
  if (accuracyMeters < 0 || accuracyMeters > 100) {
    throw new RequestError(400, "accuracyMeters must be between 0 and 100");
  }
  const speed = body.speedMetersPerSecond === undefined
    ? undefined : requireFiniteNumber(body.speedMetersPerSecond, "speedMetersPerSecond");
  const bearing = body.bearingDegrees === undefined
    ? undefined : requireFiniteNumber(body.bearingDegrees, "bearingDegrees");
  if (speed !== undefined && speed < 0) throw new RequestError(400, "speedMetersPerSecond is invalid");
  if (bearing !== undefined && (bearing < 0 || bearing >= 360)) {
    throw new RequestError(400, "bearingDegrees is invalid");
  }
  if (body.motionState !== "stationary" && body.motionState !== "driving") {
    throw new RequestError(400, "motionState is invalid");
  }
  if (typeof body.measuredAt !== "string" || !Number.isFinite(Date.parse(body.measuredAt))) {
    throw new RequestError(400, "measuredAt is invalid");
  }
  return {
    latitude, longitude, accuracyMeters,
    ...(speed === undefined ? {} : { speedMetersPerSecond: speed }),
    ...(bearing === undefined ? {} : { bearingDegrees: bearing }),
    motionState: body.motionState,
    measuredAt: body.measuredAt
  };
}

function validateMessageRequestInput(value: unknown): string {
  const body = requireObject(value);
  const recipientUserId = requireString(body.recipientUserId, "recipientUserId");
  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(recipientUserId)) {
    throw new RequestError(400, "recipientUserId must be a valid UUID");
  }
  return recipientUserId;
}

function validatePushTokenInput(value: unknown): { token: string; platform: "android" | "ios" } {
  const body = requireObject(value);
  const token = requireString(body.token, "token").trim();
  if (token.length < 20 || token.length > 4096) throw new RequestError(400, "token is invalid");
  if (body.platform !== "android" && body.platform !== "ios") {
    throw new RequestError(400, "platform must be android or ios");
  }
  return { token, platform: body.platform };
}

function requireFiniteNumber(value: unknown, field: string): number {
  if (typeof value !== "number" || !Number.isFinite(value)) {
    throw new RequestError(400, `${field} must be a finite number`);
  }
  return value;
}

function requireAccessToken(request: IncomingMessage): string {
  const authorization = request.headers.authorization;
  const match = authorization?.match(/^Bearer ([A-Za-z0-9_-]{40,128})$/);
  if (!match?.[1]) throw new UnauthorizedError("Missing or invalid authorization header");
  return match[1];
}

function requireObject(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    throw new RequestError(400, "Request body must be a JSON object");
  }
  return value as Record<string, unknown>;
}

function requireString(value: unknown, field: string): string {
  if (typeof value !== "string" || !value) throw new RequestError(400, `${field} is required`);
  return value;
}

function requireEmail(value: unknown): string {
  const email = requireString(value, "email").trim().toLowerCase();
  if (email.length > 254 || !EMAIL_PATTERN.test(email)) {
    throw new RequestError(400, "Email address is invalid");
  }
  return email;
}

function requirePassword(value: unknown): string {
  const password = requireString(value, "password");
  if (password.length < 8 || password.length > 128) {
    throw new RequestError(400, "Password must contain between 8 and 128 characters");
  }
  return password;
}

function sendJson(response: ServerResponse, status: number, body: unknown, sensitive = false): void {
  response.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    ...(sensitive ? { "cache-control": "no-store" } : {})
  });
  response.end(JSON.stringify(body));
}
