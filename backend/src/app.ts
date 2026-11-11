import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import { InvalidResetCodeError, type PasswordResetOperations } from "./auth/password-reset.js";
import { isValidTimeZone, type RouteInput, type RouteService, TooManyRoutesError } from "./routes/service.js";
import type { TestDataService } from "./admin/test-data.js";
import type { PoiService } from "./pois/service.js";
import type { RoadNameService } from "./places/names.js";
import {
  type AuthOperations,
  type LoginInput,
  type RegisterInput,
  VEHICLE_TYPES,
  type VehicleType,
  type UpdateProfileInput,
  type DriverLocationInput,
  AccountBannedError,
  InvalidCredentialsError,
  ProfileConflictError,
  RegistrationConflictError,
  UnauthorizedError,
  PendingMessageRequestError,
  DriverNotAvailableError,
  ChatRequestsDisabledError
} from "./auth/types.js";
import {
  type ChatOperations,
  type ReportInput,
  BlockedError,
  InvalidTargetError,
  NotFoundError,
  RequestAlreadyHandledError
} from "./chat/types.js";
import { InvalidWordError } from "./games/words.js";
import { isValidBet } from "./jams/bets.js";
import { type LiveService, LiveUnavailableError } from "./live/service.js";
import { isSummaryLanguage, type JamSummaryService, SummaryRateLimitError, SummaryUnavailableError } from "./jams/summary.js";
import { GAME_TYPES, InvalidMoveError, isGameType } from "./games/logic.js";
import { type Game, type GameOperations, GameStateError } from "./games/types.js";
import { type JamOperations, JamBetClosedError, JamSlfStateError, NotJamMemberError } from "./jams/types.js";
import { MAX_VOICE_BYTES, MAX_VOICE_DURATION_MS } from "./voice/store.js";
import {
  MessageBlockedError,
  ModerationService,
  MutedError,
  NotAdminError,
  type ReportResolution
} from "./moderation/service.js";
import { InvalidRatingCommentError, RatingLimitError, RatingNotAllowedError, type RatingService } from "./ratings/service.js";
import { isRatingReason } from "./ratings/rules.js";
import {
  InvalidChannelError,
  MAX_RANGE_KM,
  MAX_TRANSMISSION_MS,
  MIN_RANGE_KM,
  normalizeChannel,
  type RadioService,
  type RadioTarget
} from "./radio/service.js";
import { AuthRateLimiter, MessagingRateLimiter, RateLimitExceededError } from "./rate-limit.js";
import { MAX_PHOTO_BYTES } from "./reports/photo.js";
import {
  type CreateTrafficReportInput,
  type VoiceReportInput,
  type TrafficReportOperations,
  InvalidPhotoError,
  isTrafficReportType,
  LocationRequiredError,
  ReportTooFarError,
  MAX_REPORT_TEXT_LENGTH,
  TRAFFIC_REPORT_TYPES
} from "./reports/types.js";
import {
  type PrivacyOperations,
  OutdatedConsentVersionError,
  WrongPasswordError
} from "./privacy/types.js";

const MAX_BODY_BYTES = 16 * 1024;
const MAX_PROFILE_IMAGE_BYTES = 2 * 1024 * 1024;
const PROFILE_IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
/** Local testing only: RELAXED_AUTH_FOR_TESTING=true allows short usernames/passwords and any email. Off by default. */
const relaxedAuthForTesting = () => process.env.RELAXED_AUTH_FOR_TESTING === "true";
const minUsernameLength = () => (relaxedAuthForTesting() ? 1 : 3);
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MAX_MESSAGE_LENGTH = 1000;
const DEFAULT_MESSAGE_PAGE_SIZE = 30;
const MAX_MESSAGE_PAGE_SIZE = 100;
const PLATE_DISTRICT_PATTERN = /^[A-ZÄÖÜ]{1,3}$/;
const REPORT_REASONS =new Set(["spam", "harassment", "inappropriate", "other"]);

export interface AppDependencies {
  auth?: AuthOperations;
  passwordReset?: PasswordResetOperations;
  chat?: ChatOperations;
  games?: GameOperations;
  jams?: JamOperations;
  routes?: Pick<RouteService, "listRoutes" | "createRoute" | "deleteRoute">;
  reports?: TrafficReportOperations;
  privacy?: PrivacyOperations;
  radio?: RadioService;
  moderation?: ModerationService;
  ratings?: RatingService;
  jamSummary?: JamSummaryService;
  live?: LiveService;
  testData?: TestDataService;
  pois?: PoiService;
  roadNames?: RoadNameService;
  rateLimiter?: AuthRateLimiter;
  messagingLimiter?: MessagingRateLimiter;
}

class RequestError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

export function createApp(dependencies: AppDependencies = {}): Server {
  const appDependencies = {
    ...dependencies,
    rateLimiter: dependencies.rateLimiter ?? new AuthRateLimiter(),
    messagingLimiter: dependencies.messagingLimiter ?? new MessagingRateLimiter()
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
      } else if (error instanceof ChatRequestsDisabledError) {
        sendJson(response, 409, { error: "Driver does not accept chat requests", code: "chat_requests_disabled" });
      } else if (error instanceof NotFoundError) {
        sendJson(response, 404, { error: "Not found" });
      } else if (error instanceof BlockedError) {
        sendJson(response, 403, { error: "This conversation is blocked" });
      } else if (error instanceof RequestAlreadyHandledError) {
        sendJson(response, 409, { error: "Message request was already answered" });
      } else if (error instanceof InvalidTargetError) {
        sendJson(response, 400, { error: "You cannot do this to yourself" });
      } else if (error instanceof InvalidWordError) {
        sendJson(response, 400, { error: error.message, code: "invalid_word" });
      } else if (error instanceof InvalidMoveError) {
        sendJson(response, 400, { error: "This move is not allowed" });
      } else if (error instanceof InvalidResetCodeError) {
        sendJson(response, 400, { error: "Invalid code", code: "invalid_reset_code" });
      } else if (error instanceof TooManyRoutesError) {
        sendJson(response, 409, { error: error.message, code: "too_many_routes" });
      } else if (error instanceof JamSlfStateError) {
        sendJson(response, 409, { error: error.message });
      } else if (error instanceof JamBetClosedError) {
        sendJson(response, 409, { error: error.message, code: "jam_over" });
      } else if (error instanceof NotJamMemberError) {
        sendJson(response, 403, { error: "You are not a member of this jam group" });
      } else if (error instanceof LocationRequiredError) {
        sendJson(response, 409, { error: "Current location required", code: "location_required" });
      } else if (error instanceof ReportTooFarError) {
        sendJson(response, 400, { error: "Report place is too far from your position", code: "report_too_far" });
      } else if (error instanceof InvalidPhotoError) {
        sendJson(response, 400, { error: error.message });
      } else if (error instanceof WrongPasswordError) {
        sendJson(response, 403, { error: "Wrong password", code: "wrong_password" });
      } else if (error instanceof MessageBlockedError) {
        sendJson(response, 422, {
          error: "Message blocked by the filter",
          code: "message_blocked",
          step: error.strike.step,
          mutedUntil: error.strike.mutedUntil
        });
      } else if (error instanceof MutedError) {
        sendJson(response, 403, { error: "You are muted", code: "muted", mutedUntil: error.mutedUntil });
      } else if (error instanceof AccountBannedError) {
        sendJson(response, 403, { error: "This account is locked", code: "banned" });
      } else if (error instanceof NotAdminError) {
        sendJson(response, 403, { error: "Admin only", code: "not_admin" });
      } else if (error instanceof OutdatedConsentVersionError) {
        sendJson(response, 409, { error: error.message, code: "outdated_privacy_version" });
      } else if (error instanceof LiveUnavailableError) {
        sendJson(response, 503, { error: "Live radio not available", code: "live_unavailable" });
      } else if (error instanceof SummaryUnavailableError) {
        sendJson(response, 503, { error: "Summary not available", code: "summary_unavailable" });
      } else if (error instanceof SummaryRateLimitError) {
        response.setHeader("retry-after", error.retryAfterSeconds.toString());
        sendJson(response, 429, { error: "Too many summaries", code: "summary_rate_limit", retryAfterSeconds: error.retryAfterSeconds });
      } else if (error instanceof RatingNotAllowedError) {
        sendJson(response, 403, { error: error.message, code: "rating_not_allowed" });
      } else if (error instanceof RatingLimitError) {
        sendJson(response, 429, { error: error.message, code: "rating_limit" });
      } else if (error instanceof InvalidRatingCommentError) {
        sendJson(response, 400, { error: error.message, code: "invalid_comment" });
      } else if (error instanceof GameStateError) {
        sendJson(response, 409, { error: error.message });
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

  if (request.method === "POST" && request.url === "/auth/password-reset") {
    if (!dependencies.passwordReset) throw new RequestError(503, "Password reset is not available");
    const email = requireEmail(requireObject(await readJsonBody(request)).email);
    dependencies.rateLimiter?.checkPasswordReset(clientIdentifier(request), email);
    await dependencies.passwordReset.requestReset(email);
    sendJson(response, 202, { accepted: true }, true);
    return;
  }

  if (request.method === "POST" && request.url === "/auth/password-reset/confirm") {
    if (!dependencies.passwordReset) throw new RequestError(503, "Password reset is not available");
    const body = requireObject(await readJsonBody(request));
    const email = requireEmail(body.email);
    const code = requireString(body.code, "code");
    const password = requirePassword(body.password);
    dependencies.rateLimiter?.checkLogin(clientIdentifier(request), email);
    await dependencies.passwordReset.confirmReset(email, code, password);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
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
    const user = await requireAuthService(dependencies).getProfile(token);
    sendJson(response, 200, { user: await withAdminFlag(dependencies, user) }, true);
    return;
  }

  if (request.url === "/me/road" && request.method === "GET") {
    if (!dependencies.roadNames) throw new RequestError(503, "Road names are not available");
    sendJson(response, 200, { road: await dependencies.roadNames.ownRoad(requireAccessToken(request)) }, true);
    return;
  }

  if (request.url === "/me/routes" && (request.method === "GET" || request.method === "POST")) {
    if (!dependencies.routes) throw new RequestError(503, "Routes are not available");
    const token = requireAccessToken(request);
    const routes = request.method === "GET"
      ? await dependencies.routes.listRoutes(token)
      : await dependencies.routes.createRoute(token, validateRouteInput(await readJsonBody(request)));
    sendJson(response, 200, { routes }, true);
    return;
  }

  const routeMatch = request.url?.match(/^\/me\/routes\/([^/]+)$/);
  if (routeMatch && request.method === "DELETE") {
    if (!dependencies.routes) throw new RequestError(503, "Routes are not available");
    await dependencies.routes.deleteRoute(requireAccessToken(request), requireUuid(routeMatch[1], "routeId"));
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return;
  }

  if (request.url === "/pois" && request.method === "GET") {
    if (!dependencies.pois) throw new RequestError(503, "Places are not available");
    sendJson(response, 200, { pois: await dependencies.pois.listPois(requireAccessToken(request)) }, true);
    return;
  }

  if (request.url === "/admin/test-data" && (request.method === "GET" || request.method === "DELETE")) {
    if (!dependencies.testData) throw new RequestError(503, "Test data cleanup is not available");
    const token = requireAccessToken(request);
    const summary = request.method === "GET"
      ? await dependencies.testData.preview(token)
      : await dependencies.testData.remove(token);
    sendJson(response, 200, { summary }, true);
    return;
  }

  if (request.url?.startsWith("/ratings/") || request.url?.startsWith("/me/ratings") || request.url?.startsWith("/admin/ratings")) {
    if (await routeRatingRequest(request, response, dependencies)) return;
  }

  if (request.url === "/admin/reports" && request.method === "GET") {
    const moderation = requireModeration(dependencies);
    sendJson(response, 200, { cases: await moderation.listOpenCases(requireAccessToken(request)) }, true);
    return;
  }

  const adminCaseMatch = request.url?.match(/^\/admin\/users\/([^/]+)\/(resolve|unban)$/);
  if (adminCaseMatch && request.method === "POST") {
    const moderation = requireModeration(dependencies);
    const token = requireAccessToken(request);
    const userId = requireUuid(adminCaseMatch[1], "userId");
    if (adminCaseMatch[2] === "unban") {
      await moderation.unban(token, userId);
      sendJson(response, 200, { ok: true });
      return;
    }
    const resolution = requireObject(await readJsonBody(request)).resolution;
    if (resolution !== "dismissed" && resolution !== "strike" && resolution !== "ban") {
      throw new RequestError(400, "resolution must be dismissed, strike or ban");
    }
    sendJson(response, 200, { strike: await moderation.resolveCase(token, userId, resolution as ReportResolution) }, true);
    return;
  }

  if (request.method === "GET" && request.url === "/me/privacy") {
    const token = requireAccessToken(request);
    sendJson(response, 200, { consent: await requirePrivacyService(dependencies).getConsent(token) }, true);
    return;
  }

  if (request.method === "PUT" && request.url === "/me/privacy") {
    const token = requireAccessToken(request);
    const version = requireObject(await readJsonBody(request)).version;
    if (typeof version !== "number" || !Number.isInteger(version)) {
      throw new RequestError(400, "version must be an integer");
    }
    sendJson(response, 200, { consent: await requirePrivacyService(dependencies).recordConsent(token, version) }, true);
    return;
  }

  if (request.method === "GET" && request.url === "/me/data-export") {
    const token = requireAccessToken(request);
    const data = await requirePrivacyService(dependencies).exportData(token);
    response.setHeader("content-disposition", 'attachment; filename="trafficjam-daten.json"');
    sendJson(response, 200, data, true);
    return;
  }

  if (request.method === "POST" && request.url === "/me/delete-account") {
    const token = requireAccessToken(request);
    const password = requireString(requireObject(await readJsonBody(request)).password, "password");
    // Same limits as the login, keyed by session, so the password cannot be guessed here.
    const rateLimiter = dependencies.rateLimiter;
    rateLimiter?.checkLogin(clientIdentifier(request), token);
    try {
      await requirePrivacyService(dependencies).deleteAccount(token, password);
    } catch (error) {
      if (error instanceof WrongPasswordError) rateLimiter?.recordLoginFailure(token);
      throw error;
    }
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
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
      { user: await withAdminFlag(dependencies, await requireAuthService(dependencies).updateProfile(token, input)) },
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
    dependencies.messagingLimiter?.checkMessageRequest(token);
    await dependencies.moderation?.assertCanSend(token);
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

  if (await routeChatRequest(request, response, dependencies)) return;
  if (await routeTrafficReportRequest(request, response, dependencies)) return;
  if (request.method === "POST" && request.url === "/live/token") {
    if (!dependencies.live) throw new LiveUnavailableError("Live radio service missing");
    const body = requireObject(await readJsonBody(request));
    const token = requireAccessToken(request);
    let target: { groupId: string } | { channel: string };
    if (body.groupId !== undefined) target = { groupId: requireUuid(body.groupId, "groupId") };
    else if (typeof body.channel === "string") target = { channel: body.channel };
    else throw new RequestError(400, "groupId or channel required");
    try {
      sendJson(response, 200, await dependencies.live.access(token, target), true);
    } catch (error) {
      if (error instanceof InvalidChannelError) throw new RequestError(400, error.message);
      throw error;
    }
    return;
  }

  if (await routeRadioRequest(request, response, dependencies)) return;

  sendJson(response, 404, { error: "Not found" });
}

async function routeChatRequest(
  request: IncomingMessage,
  response: ServerResponse,
  dependencies: AppDependencies
): Promise<boolean> {
  const url = new URL(request.url ?? "/", "http://localhost");
  const path = url.pathname;

  if (request.method === "GET" && path === "/message-requests") {
    const token = requireAccessToken(request);
    sendJson(response, 200, await requireChatService(dependencies).listMessageRequests(token), true);
    return true;
  }

  const respondMatch = path.match(/^\/message-requests\/([^/]+)\/(accept|reject)$/);
  if (request.method === "POST" && respondMatch) {
    const token = requireAccessToken(request);
    const requestId = requireUuid(respondMatch[1], "requestId");
    const accept = respondMatch[2] === "accept";
    sendJson(
      response,
      200,
      await requireChatService(dependencies).respondToMessageRequest(token, requestId, accept),
      true
    );
    return true;
  }

  if (request.method === "GET" && path === "/conversations") {
    const token = requireAccessToken(request);
    sendJson(
      response,
      200,
      { conversations: await requireChatService(dependencies).listConversations(token) },
      true
    );
    return true;
  }

  const messagesMatch = path.match(/^\/conversations\/([^/]+)\/messages$/);
  if (messagesMatch && request.method === "GET") {
    const token = requireAccessToken(request);
    const conversationId = requireUuid(messagesMatch[1], "conversationId");
    const before = url.searchParams.get("before");
    const limitParam = url.searchParams.get("limit");
    const limit = limitParam === null ? DEFAULT_MESSAGE_PAGE_SIZE : Number(limitParam);
    if (!Number.isInteger(limit) || limit < 1 || limit > MAX_MESSAGE_PAGE_SIZE) {
      throw new RequestError(400, `limit must be between 1 and ${MAX_MESSAGE_PAGE_SIZE}`);
    }
    sendJson(
      response,
      200,
      await requireChatService(dependencies).getMessages(token, conversationId, {
        ...(before === null ? {} : { before: requireUuid(before, "before") }),
        limit
      }),
      true
    );
    return true;
  }

  if (messagesMatch && request.method === "POST") {
    const token = requireAccessToken(request);
    const conversationId = requireUuid(messagesMatch[1], "conversationId");
    const body = validateChatMessageInput(await readJsonBody(request));
    dependencies.messagingLimiter?.checkMessage(token);
    await dependencies.moderation?.checkMessage(token, body);
    sendJson(
      response,
      201,
      { message: await requireChatService(dependencies).sendMessage(token, conversationId, body) },
      true
    );
    return true;
  }

  const readMatch = path.match(/^\/conversations\/([^/]+)\/read$/);
  if (request.method === "POST" && readMatch) {
    const token = requireAccessToken(request);
    const conversationId = requireUuid(readMatch[1], "conversationId");
    await requireChatService(dependencies).markConversationRead(token, conversationId);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return true;
  }

  if (request.method === "POST" && path === "/blocks") {
    const token = requireAccessToken(request);
    const userId = requireUuid(requireObject(await readJsonBody(request)).userId, "userId");
    await requireChatService(dependencies).blockUser(token, userId);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return true;
  }

  if (request.method === "GET" && path === "/blocks") {
    const token = requireAccessToken(request);
    sendJson(response, 200, { users: await requireChatService(dependencies).listBlockedUsers(token) }, true);
    return true;
  }

  const unblockMatch = path.match(/^\/blocks\/([^/]+)$/);
  if (request.method === "DELETE" && unblockMatch) {
    const token = requireAccessToken(request);
    const userId = requireUuid(unblockMatch[1], "userId");
    await requireChatService(dependencies).unblockUser(token, userId);
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return true;
  }

  const currentGameMatch = path.match(/^\/conversations\/([^/]+)\/game$/);
  if (request.method === "GET" && currentGameMatch) {
    const token = requireAccessToken(request);
    const conversationId = requireUuid(currentGameMatch[1], "conversationId");
    sendJson(
      response,
      200,
      { game: await requireGameService(dependencies).getCurrentGame(token, conversationId) },
      true
    );
    return true;
  }

  const inviteMatch = path.match(/^\/conversations\/([^/]+)\/games$/);
  if (request.method === "POST" && inviteMatch) {
    const token = requireAccessToken(request);
    const conversationId = requireUuid(inviteMatch[1], "conversationId");
    const body = requireObject(await readJsonBody(request));
    const type = body.type;
    if (!isGameType(type)) throw new RequestError(400, `type must be one of ${GAME_TYPES.join(", ")}`);
    sendJson(
      response,
      201,
      { game: await requireGameService(dependencies).inviteToGame(token, conversationId, type, body.word) },
      true
    );
    return true;
  }

  const shipsMatch = path.match(/^\/games\/([^/]+)\/ships$/);
  if (request.method === "GET" && shipsMatch) {
    const token = requireAccessToken(request);
    const gameId = requireUuid(shipsMatch[1], "gameId");
    sendJson(response, 200, { cells: await requireGameService(dependencies).getOwnShips(token, gameId) }, true);
    return true;
  }

  const wordMatch = path.match(/^\/games\/([^/]+)\/word$/);
  if (request.method === "GET" && wordMatch) {
    const token = requireAccessToken(request);
    const gameId = requireUuid(wordMatch[1], "gameId");
    sendJson(response, 200, { word: await requireGameService(dependencies).getOwnWord(token, gameId) }, true);
    return true;
  }

  const gameActionMatch = path.match(/^\/games\/([^/]+)\/(accept|decline|moves|words|timeout|end)$/);
  if (request.method === "POST" && gameActionMatch) {
    const token = requireAccessToken(request);
    const gameId = requireUuid(gameActionMatch[1], "gameId");
    const games = requireGameService(dependencies);
    let game: Game;
    switch (gameActionMatch[2]) {
      case "accept":
      case "decline":
        game = await games.respondToGameInvite(token, gameId, gameActionMatch[2] === "accept");
        break;
      case "moves": {
        const move = requireObject(await readJsonBody(request)).move;
        // The game checks the exact range: cell, column, answer, battleship cell or a letter (code point).
        if (typeof move !== "number" || !Number.isInteger(move) || move < 0 || move > 0x10ffff) {
          throw new RequestError(400, "move must be a cell or column index");
        }
        game = await games.makeMove(token, gameId, move);
        break;
      }
      case "words":
        game = await games.playWord(token, gameId, requireObject(await readJsonBody(request)).word);
        break;
      case "timeout":
        game = await games.claimTimeout(token, gameId);
        break;
      default:
        game = await games.endGame(token, gameId);
    }
    sendJson(response, 200, { game }, true);
    return true;
  }

  if (request.method === "GET" && path === "/jam-groups") {
    const token = requireAccessToken(request);
    sendJson(response, 200, { groups: await requireJamService(dependencies).listJamGroups(token) }, true);
    return true;
  }

  const jamGroupMatch = path.match(/^\/jam-groups\/([^/]+)$/);
  if (request.method === "GET" && jamGroupMatch) {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamGroupMatch[1], "groupId");
    sendJson(response, 200, { group: await requireJamService(dependencies).getJamGroup(token, groupId) }, true);
    return true;
  }

  const jamReadMatch = path.match(/^\/jam-groups\/([^/]+)\/read$/);
  if (request.method === "POST" && jamReadMatch) {
    const token = requireAccessToken(request);
    await requireJamService(dependencies).markJamGroupRead(token, requireUuid(jamReadMatch[1], "groupId"));
    response.writeHead(204, { "cache-control": "no-store" });
    response.end();
    return true;
  }

  const jamActionMatch = path.match(/^\/jam-groups\/([^/]+)\/(join|leave|decline|clearing)$/);
  if (request.method === "POST" && jamActionMatch) {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamActionMatch[1], "groupId");
    const jams = requireJamService(dependencies);
    if (jamActionMatch[2] === "join") {
      sendJson(response, 200, { group: await jams.joinJamGroup(token, groupId) }, true);
    } else if (jamActionMatch[2] === "clearing") {
      sendJson(response, 200, { group: await jams.reportClearing(token, groupId) }, true);
    } else {
      if (jamActionMatch[2] === "leave") await jams.leaveJamGroup(token, groupId);
      else await jams.declineJamInvite(token, groupId);
      response.writeHead(204, { "cache-control": "no-store" });
      response.end();
    }
    return true;
  }

  const jamSummaryMatch = path.match(/^\/jam-groups\/([^/]+)\/summary$/);
  if (jamSummaryMatch && request.method === "GET") {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamSummaryMatch[1], "groupId");
    if (!dependencies.jamSummary) throw new SummaryUnavailableError("Summary service missing");
    const lang = url.searchParams.get("lang");
    sendJson(response, 200, await dependencies.jamSummary.summarize(token, groupId, isSummaryLanguage(lang) ? lang : "de"), true);
    return true;
  }

  const jamBetsMatch = path.match(/^\/jam-groups\/([^/]+)\/bets$/);
  if (jamBetsMatch && request.method === "GET") {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamBetsMatch[1], "groupId");
    sendJson(response, 200, await requireJamService(dependencies).listBets(token, groupId), true);
    return true;
  }

  if (jamBetsMatch && request.method === "POST") {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamBetsMatch[1], "groupId");
    const minutes = requireObject(await readJsonBody(request)).minutes;
    if (!isValidBet(minutes)) throw new RequestError(400, "minutes must be a whole number from 1 to 600");
    sendJson(response, 200, await requireJamService(dependencies).placeBet(token, groupId, minutes), true);
    return true;
  }

  const jamSlfMatch = path.match(/^\/jam-groups\/([^/]+)\/slf(\/answers)?$/);
  if (jamSlfMatch && (request.method === "GET" || request.method === "POST")) {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamSlfMatch[1], "groupId");
    const jams = requireJamService(dependencies);
    let round;
    if (jamSlfMatch[2]) {
      if (request.method !== "POST") throw new RequestError(405, "Method not allowed");
      round = await jams.answerSlfRound(token, groupId, requireObject(await readJsonBody(request)));
    } else {
      round = request.method === "POST" ? await jams.startSlfRound(token, groupId) : await jams.getSlfRound(token, groupId);
    }
    sendJson(response, 200, { round }, true);
    return true;
  }

  const jamMessagesMatch = path.match(/^\/jam-groups\/([^/]+)\/messages$/);
  if (jamMessagesMatch && request.method === "GET") {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamMessagesMatch[1], "groupId");
    const before = url.searchParams.get("before");
    const limitParam = url.searchParams.get("limit");
    const limit = limitParam === null ? DEFAULT_MESSAGE_PAGE_SIZE : Number(limitParam);
    if (!Number.isInteger(limit) || limit < 1 || limit > MAX_MESSAGE_PAGE_SIZE) {
      throw new RequestError(400, `limit must be between 1 and ${MAX_MESSAGE_PAGE_SIZE}`);
    }
    sendJson(
      response,
      200,
      await requireJamService(dependencies).getJamMessages(token, groupId, {
        ...(before === null ? {} : { before: requireUuid(before, "before") }),
        limit
      }),
      true
    );
    return true;
  }

  if (jamMessagesMatch && request.method === "POST") {
    const token = requireAccessToken(request);
    const groupId = requireUuid(jamMessagesMatch[1], "groupId");
    const body = validateChatMessageInput(await readJsonBody(request));
    dependencies.messagingLimiter?.checkMessage(token);
    await dependencies.moderation?.checkMessage(token, body);
    sendJson(response, 201, { message: await requireJamService(dependencies).sendJamMessage(token, groupId, body) }, true);
    return true;
  }

  const voiceUploadMatch = path.match(/^\/(conversations|jam-groups)\/([^/]+)\/voice$/);
  if (request.method === "POST" && voiceUploadMatch) {
    const token = requireAccessToken(request);
    const targetId = requireUuid(voiceUploadMatch[2], voiceUploadMatch[1] === "conversations" ? "conversationId" : "groupId");
    const { audio, durationMs } = await readVoiceUpload(request);
    dependencies.messagingLimiter?.checkMessage(token);
    await dependencies.moderation?.assertCanSend(token);
    if (voiceUploadMatch[1] === "conversations") {
      sendJson(response, 201, {
        message: await requireChatService(dependencies).sendVoiceMessage(token, targetId, audio, durationMs)
      }, true);
    } else {
      sendJson(response, 201, {
        message: await requireJamService(dependencies).sendJamVoiceMessage(token, targetId, audio, durationMs)
      }, true);
    }
    return true;
  }

  const voiceMatch = path.match(/^\/voice\/([^/]+)$/);
  if (request.method === "GET" && voiceMatch) {
    const token = requireAccessToken(request);
    const messageId = requireUuid(voiceMatch[1], "messageId");
    const audio = await requireChatService(dependencies).getVoice(token, messageId) ??
      await dependencies.jams?.getJamVoice(token, messageId) ?? null;
    if (!audio) throw new NotFoundError("Voice message not found");
    response.writeHead(200, {
      "content-type": "audio/mp4",
      "content-length": audio.length,
      "cache-control": "private, no-store"
    });
    response.end(audio);
    return true;
  }

  if (request.method === "POST" && path === "/reports") {
    const token = requireAccessToken(request);
    const input = validateReportInput(await readJsonBody(request));
    sendJson(response, 201, { report: await requireChatService(dependencies).reportUser(token, input) }, true);
    return true;
  }

  return false;
}

async function routeRadioRequest(
  request: IncomingMessage,
  response: ServerResponse,
  dependencies: AppDependencies
): Promise<boolean> {
  const url = new URL(request.url ?? "/", "http://localhost");
  if (!url.pathname.startsWith("/radio/")) return false;
  const radio = dependencies.radio;
  if (!radio) throw new RequestError(503, "Radio unavailable");

  if (url.pathname === "/radio/channel" && request.method === "GET") {
    sendJson(response, 200, await radio.getStatus(requireAccessToken(request)), true);
    return true;
  }
  if (url.pathname === "/radio/channel" && request.method === "PUT") {
    const token = requireAccessToken(request);
    const body = requireObject(await readJsonBody(request));
    const rangeKm = body.rangeKm;
    if (rangeKm !== undefined && (typeof rangeKm !== "number" || !Number.isInteger(rangeKm) ||
        rangeKm < MIN_RANGE_KM || rangeKm > MAX_RANGE_KM)) {
      throw new RequestError(400, `rangeKm must be between ${MIN_RANGE_KM} and ${MAX_RANGE_KM}`);
    }
    // A missing channel (Gson leaves out nulls) also means "radio off".
    const channel = body.channel == null ? null : requireRadioChannel(body.channel);
    sendJson(response, 200, await radio.setChannel(token, channel, rangeKm as number | undefined), true);
    return true;
  }
  if (url.pathname === "/radio/channels" && request.method === "GET") {
    sendJson(response, 200, { channels: await radio.listActiveChannels(requireAccessToken(request)) }, true);
    return true;
  }
  if (url.pathname === "/radio/transmissions" && request.method === "POST") {
    const token = requireAccessToken(request);
    const groupId = url.searchParams.get("groupId");
    const target: RadioTarget = groupId
      ? { groupId: requireUuid(groupId, "groupId") }
      : { channel: requireRadioChannel(url.searchParams.get("channel")) };
    const { audio, durationMs } = await readVoiceUpload(request);
    await dependencies.moderation?.assertCanSend(token);
    if (durationMs > MAX_TRANSMISSION_MS) {
      throw new RequestError(400, `Radio messages can be at most ${MAX_TRANSMISSION_MS / 1_000} seconds long`);
    }
    sendJson(response, 200, await radio.transmit(token, target, audio, durationMs), true);
    return true;
  }
  if (url.pathname === "/radio/transcripts" && request.method === "POST") {
    const token = requireAccessToken(request);
    const transcript = requireString(requireObject(await readJsonBody(request)).transcript, "transcript");
    if (transcript.length > 2_000) throw new RequestError(400, "transcript is too long");
    dependencies.messagingLimiter?.checkMessage(token);
    const strike = await requireModeration(dependencies).checkRadioTranscript(token, transcript);
    sendJson(response, 200, { flagged: strike !== null, strike }, true);
    return true;
  }
  return false;
}

function requireRadioChannel(value: unknown): string {
  try {
    return normalizeChannel(value);
  } catch (error) {
    if (error instanceof InvalidChannelError) throw new RequestError(400, error.message);
    throw error;
  }
}

async function routeTrafficReportRequest(
  request: IncomingMessage,
  response: ServerResponse,
  dependencies: AppDependencies
): Promise<boolean> {
  const path = new URL(request.url ?? "/", "http://localhost").pathname;
  if (!path.startsWith("/traffic-reports")) return false;

  const statsMatch = path.match(/^\/traffic-reports\/stats\/([^/]+)$/);
  if (statsMatch && request.method === "GET") {
    const token = requireAccessToken(request);
    const userId = statsMatch[1] === "me" ? null : requireUuid(statsMatch[1], "userId");
    sendJson(response, 200, await requireReportService(dependencies).getDriverStats(token, userId), true);
    return true;
  }

  if (path === "/traffic-reports" && request.method === "GET") {
    const token = requireAccessToken(request);
    sendJson(response, 200, { reports: await requireReportService(dependencies).listReports(token) }, true);
    return true;
  }

  if (path === "/traffic-reports/voice" && request.method === "POST") {
    const token = requireAccessToken(request);
    const input = validateVoiceReportInput(await readJsonBody(request));
    await dependencies.moderation?.assertCanSend(token);
    const result = await requireReportService(dependencies).createVoiceReport(token, input);
    sendJson(response, result.status === "created" ? 201 : 200, result, true);
    return true;
  }

  if (path === "/traffic-reports" && request.method === "POST") {
    const token = requireAccessToken(request);
    const input = validateTrafficReportInput(await readJsonBody(request));
    await dependencies.moderation?.assertCanSend(token);
    sendJson(response, 201, { report: await requireReportService(dependencies).createReport(token, input) }, true);
    return true;
  }

  const reportMatch = path.match(/^\/traffic-reports\/([^/]+)(?:\/(photo|votes|report))?$/);
  if (!reportMatch) return false;
  const reportId = requireUuid(reportMatch[1], "reportId");
  const reports = requireReportService(dependencies);

  switch (`${request.method} ${reportMatch[2] ?? ""}`) {
    case "DELETE ": {
      const token = requireAccessToken(request);
      await reports.deleteReport(token, reportId);
      response.writeHead(204, { "cache-control": "no-store" });
      response.end();
      return true;
    }
    case "PUT photo": {
      const token = requireAccessToken(request);
      const mimeType = request.headers["content-type"]?.split(";", 1)[0]?.trim().toLowerCase();
      if (mimeType !== "image/jpeg") throw new RequestError(415, "Photo must be a JPEG");
      const data = await readBinaryBody(request, MAX_PHOTO_BYTES);
      if (data.length === 0) throw new RequestError(400, "Photo must not be empty");
      sendJson(response, 200, { report: await reports.attachPhoto(token, reportId, data) }, true);
      return true;
    }
    case "GET photo": {
      const token = requireAccessToken(request);
      const photo = await reports.getPhoto(token, reportId);
      if (!photo) throw new NotFoundError("Photo not found");
      response.writeHead(200, {
        "content-type": "image/jpeg",
        "content-length": photo.length,
        "cache-control": "private, no-store"
      });
      response.end(photo);
      return true;
    }
    case "POST votes": {
      const token = requireAccessToken(request);
      const vote = requireObject(await readJsonBody(request)).vote;
      if (vote !== "still_there" && vote !== "gone") throw new RequestError(400, "vote must be still_there or gone");
      sendJson(response, 200, { report: await reports.vote(token, reportId, vote) }, true);
      return true;
    }
    case "POST report": {
      const token = requireAccessToken(request);
      const { reason, details } = validateReportReason(requireObject(await readJsonBody(request)));
      sendJson(response, 201, {
        report: await reports.reportAbuse(token, reportId, { reason, ...(details === undefined ? {} : { details }) })
      }, true);
      return true;
    }
    default:
      return false;
  }
}

function validateVoiceReportInput(value: unknown): VoiceReportInput {
  const body = requireObject(value);
  const turns = Array.isArray(body.turns) ? body.turns : [body.transcript];
  if (turns.length === 0 || turns.length > 3 || !turns.every((turn) => typeof turn === "string" && turn.trim())) {
    throw new RequestError(400, "turns must contain 1 to 3 spoken sentences");
  }
  const cleaned = (turns as string[]).map((turn) => turn.replace(/[\p{Cc}\p{Cf}]/gu, " ").trim().slice(0, 300));
  const placed = validateTrafficReportInput({ type: "other", latitude: body.latitude, longitude: body.longitude });
  return { turns: cleaned, ...(placed.position ? { position: placed.position } : {}) };
}

function validateTrafficReportInput(value: unknown): CreateTrafficReportInput {
  const body = requireObject(value);
  if (!isTrafficReportType(body.type)) {
    throw new RequestError(400, `type must be one of ${TRAFFIC_REPORT_TYPES.join(", ")}`);
  }
  let text: string | null = null;
  if (body.text !== undefined && body.text !== null) {
    if (typeof body.text !== "string" || body.text.trim().length > MAX_REPORT_TEXT_LENGTH) {
      throw new RequestError(400, `text must contain at most ${MAX_REPORT_TEXT_LENGTH} characters`);
    }
    text = body.text.trim() || null;
  }
  if (body.latitude === undefined && body.longitude === undefined) return { type: body.type, text };
  const { latitude, longitude } = body;
  if (typeof latitude !== "number" || typeof longitude !== "number" || !Number.isFinite(latitude) ||
      !Number.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
    throw new RequestError(400, "latitude and longitude must be given together as valid coordinates");
  }
  return { type: body.type, text, position: { latitude, longitude } };
}

function clientIdentifier(request: IncomingMessage): string {
  const address = request.socket.remoteAddress ?? "unknown";
  return address.startsWith("::ffff:") ? address.slice(7) : address;
}

/** The app shows the report review only to admins. */
/** Thumbs up/down between drivers; comments and reasons only reach the admin. */
async function routeRatingRequest(request: IncomingMessage, response: ServerResponse, dependencies: AppDependencies): Promise<boolean> {
  const ratings = dependencies.ratings;
  if (!ratings) throw new RequestError(503, "Ratings are not available");
  const token = requireAccessToken(request);
  const url = request.url ?? "";
  if (url === "/me/ratings/received" && request.method === "GET") {
    sendJson(response, 200, { ratings: await ratings.listReceivedDowns(token) }, true);
    return true;
  }
  const disputeMatch = url.match(/^\/me\/ratings\/([^/]+)\/dispute$/);
  if (disputeMatch && request.method === "POST") {
    await ratings.dispute(token, requireUuid(disputeMatch[1], "ratingId"));
    sendJson(response, 200, { ok: true });
    return true;
  }
  if (url === "/admin/ratings" && request.method === "GET") {
    sendJson(response, 200, { ratings: await ratings.listForReview(token) }, true);
    return true;
  }
  const reviewMatch = url.match(/^\/admin\/ratings\/([^/]+)\/(keep|delete)$/);
  if (reviewMatch && request.method === "POST") {
    await ratings.resolveReview(token, requireUuid(reviewMatch[1], "ratingId"), reviewMatch[2] === "keep");
    sendJson(response, 200, { ok: true });
    return true;
  }
  const driverMatch = url.match(/^\/ratings\/([^/]+)$/);
  if (!driverMatch) return false;
  const userId = driverMatch[1] === "me" ? null : requireUuid(driverMatch[1], "userId");
  if (request.method === "GET") {
    sendJson(response, 200, { rating: await ratings.getSummary(token, userId) }, true);
    return true;
  }
  if (!userId) throw new RequestError(400, "You cannot rate yourself");
  if (request.method === "PUT") {
    const body = requireObject(await readJsonBody(request));
    const value = body.value;
    if (value !== 1 && value !== -1) throw new RequestError(400, "value must be 1 or -1");
    if (value === -1 && !isRatingReason(body.reason)) throw new RequestError(400, "A thumbs down needs a reason");
    const reason = value === -1 && isRatingReason(body.reason) ? body.reason : null;
    sendJson(response, 200, { rating: await ratings.rate(token, userId, value, reason, body.comment) }, true);
    return true;
  }
  if (request.method === "DELETE") {
    sendJson(response, 200, { rating: await ratings.removeRating(token, userId) }, true);
    return true;
  }
  return false;
}

async function withAdminFlag<T extends { email: string }>(dependencies: AppDependencies, user: T): Promise<T & { isAdmin: boolean }> {
  return { ...user, isAdmin: dependencies.moderation?.isAdmin(user) ?? false };
}

function requireModeration(dependencies: AppDependencies): ModerationService {
  if (!dependencies.moderation) throw new RequestError(503, "Moderation unavailable");
  return dependencies.moderation;
}

function requireAuthService(dependencies: AppDependencies): AuthOperations {
  if (!dependencies.auth) throw new RequestError(503, "Authentication service unavailable");
  return dependencies.auth;
}

function requireChatService(dependencies: AppDependencies): ChatOperations {
  if (!dependencies.chat) throw new RequestError(503, "Chat service unavailable");
  return dependencies.chat;
}

function requireJamService(dependencies: AppDependencies): JamOperations {
  if (!dependencies.jams) throw new RequestError(503, "Jam service unavailable");
  return dependencies.jams;
}

function requireReportService(dependencies: AppDependencies): TrafficReportOperations {
  if (!dependencies.reports) throw new RequestError(503, "Traffic report service unavailable");
  return dependencies.reports;
}

function requirePrivacyService(dependencies: AppDependencies): PrivacyOperations {
  if (!dependencies.privacy) throw new RequestError(503, "Privacy service unavailable");
  return dependencies.privacy;
}

function requireGameService(dependencies: AppDependencies): GameOperations {
  if (!dependencies.games) throw new RequestError(503, "Game service unavailable");
  return dependencies.games;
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
    if (size > maximumBytes) throw new RequestError(413, "Upload is too large");
    chunks.push(buffer);
  }
  return Buffer.concat(chunks);
}

const VOICE_CONTENT_TYPES = new Set(["audio/mp4", "audio/m4a", "audio/aac", "audio/x-m4a"]);

/** Voice uploads are the raw AAC/M4A bytes; the duration comes in the x-duration-ms header. */
async function readVoiceUpload(request: IncomingMessage): Promise<{ audio: Buffer; durationMs: number }> {
  const contentType = request.headers["content-type"]?.split(";")[0]?.trim().toLowerCase() ?? "";
  if (!VOICE_CONTENT_TYPES.has(contentType)) throw new RequestError(415, "Voice messages must be AAC/M4A audio");
  const durationMs = Number(request.headers["x-duration-ms"]);
  if (!Number.isInteger(durationMs) || durationMs < 500 || durationMs > MAX_VOICE_DURATION_MS) {
    throw new RequestError(400, `x-duration-ms must be between 500 and ${MAX_VOICE_DURATION_MS}`);
  }
  const audio = await readBinaryBody(request, MAX_VOICE_BYTES);
  if (audio.length < 100) throw new RequestError(400, "Voice message is empty");
  return { audio, durationMs };
}

function validateRoutePoint(value: unknown, name: string): RouteInput["start"] {
  const point = requireObject(value);
  const latitude = requireFiniteNumber(point.latitude, `${name}.latitude`);
  const longitude = requireFiniteNumber(point.longitude, `${name}.longitude`);
  if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) throw new RequestError(400, `${name} is invalid`);
  return { latitude, longitude };
}

function optionalWholeNumber(value: unknown, name: string, min: number, max: number): number | null {
  if (value === undefined || value === null) return null;
  if (typeof value !== "number" || !Number.isInteger(value) || value < min || value > max) {
    throw new RequestError(400, `${name} must be between ${min} and ${max}`);
  }
  return value;
}

function validateRouteInput(value: unknown): RouteInput {
  const body = requireObject(value);
  const name = requireString(body.name, "name").trim();
  if (name.length < 1 || name.length > 40) throw new RequestError(400, "name must have 1 to 40 characters");
  const fromMinute = optionalWholeNumber(body.fromMinute, "fromMinute", 0, 1439);
  const toMinute = optionalWholeNumber(body.toMinute, "toMinute", 0, 1439);
  if ((fromMinute === null) !== (toMinute === null)) throw new RequestError(400, "fromMinute and toMinute belong together");
  const timeZone = requireString(body.timeZone, "timeZone");
  if (!isValidTimeZone(timeZone)) throw new RequestError(400, "timeZone is invalid");
  return {
    name,
    start: validateRoutePoint(body.start, "start"),
    end: validateRoutePoint(body.end, "end"),
    days: optionalWholeNumber(body.days, "days", 1, 127),
    fromMinute,
    toMinute,
    timeZone
  };
}

function validateRegisterInput(value: unknown): RegisterInput {
  const body = requireObject(value);
  const email = requireEmail(body.email);
  const username = requireString(body.username, "username").trim();
  const password = requirePassword(body.password);

  if (username.length < minUsernameLength() || username.length > 30) {
    throw new RequestError(400, "Username must contain between 3 and 30 characters");
  }
  if (body.ageConfirmed !== true) {
    throw new RequestError(400, "ageConfirmed must be true (minimum age 16)");
  }
  const input: RegisterInput = { email, username, password, ageConfirmed: true };
  if (body.vehicleType !== undefined) input.vehicleType = validateVehicleType(body.vehicleType);
  return input;
}

function validateVehicleType(value: unknown): VehicleType {
  if (typeof value !== "string" || !(VEHICLE_TYPES as readonly string[]).includes(value)) {
    throw new RequestError(400, "vehicleType must be car, truck or motorcycle");
  }
  return value as VehicleType;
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
    if (username.length < minUsernameLength() || username.length > 30) {
      throw new RequestError(400, "Username must contain between 3 and 30 characters");
    }
    input.username = username;
  }

  if (body.nickname !== undefined) input.nickname = validateNickname(body.nickname);
  if (body.spokenLanguages !== undefined) input.spokenLanguages = validateSpokenLanguages(body.spokenLanguages);
  if (body.vehicleType !== undefined) input.vehicleType = validateVehicleType(body.vehicleType);

  if (body.visibilityEnabled !== undefined) {
    if (typeof body.visibilityEnabled !== "boolean") {
      throw new RequestError(400, "visibilityEnabled must be a boolean");
    }
    input.visibilityEnabled = body.visibilityEnabled;
  }

  if (body.nearbyRadiusMeters !== undefined) {
    if (typeof body.nearbyRadiusMeters !== "number" || !Number.isInteger(body.nearbyRadiusMeters) ||
        body.nearbyRadiusMeters < 250 || body.nearbyRadiusMeters > 50_000) {
      throw new RequestError(400, "nearbyRadiusMeters must be between 250 and 50000");
    }
    input.nearbyRadiusMeters = body.nearbyRadiusMeters;
  }

  if (body.chatRequestsEnabled !== undefined) {
    if (typeof body.chatRequestsEnabled !== "boolean") {
      throw new RequestError(400, "chatRequestsEnabled must be a boolean");
    }
    input.chatRequestsEnabled = body.chatRequestsEnabled;
  }

  if (body.car !== undefined) input.car = optionalProfileText(body.car, "car", 40);
  if (body.statusText !== undefined) input.statusText = optionalProfileText(body.statusText, "statusText", 80);
  if (body.plateDistrict !== undefined) {
    const district = optionalProfileText(body.plateDistrict, "plateDistrict", 3)?.toUpperCase() ?? null;
    if (district !== null && !PLATE_DISTRICT_PATTERN.test(district)) {
      throw new RequestError(400, "plateDistrict must contain 1 to 3 letters");
    }
    input.plateDistrict = district;
  }

  if (Object.keys(input).length === 0) {
    throw new RequestError(400, "At least one profile field must be provided");
  }
  return input;
}

/** "Ich spreche": up to 6 distinct ISO 639-1 codes, lower case. An empty list clears it. */
export function validateSpokenLanguages(value: unknown): string[] {
  if (!Array.isArray(value) || !value.every((code) => typeof code === "string" && /^[a-zA-Z]{2}$/.test(code))) {
    throw new RequestError(400, "spokenLanguages must be a list of two-letter language codes");
  }
  const codes = [...new Set((value as string[]).map((code) => code.toLowerCase()))];
  if (codes.length > 6) throw new RequestError(400, "spokenLanguages may contain at most 6 languages");
  return codes;
}

/**
 * Optional nickname: control characters removed, spaces collapsed, 2 to 20 characters.
 * An empty string or null clears it. Nicknames need not be unique; the user id identifies a driver.
 */
export function validateNickname(value: unknown): string | null {
  if (value === null) return null;
  if (typeof value !== "string") throw new RequestError(400, "nickname must be a string or null");
  const nickname = value.replace(/[\p{Cc}\p{Cf}]/gu, "").replace(/\s+/g, " ").trim();
  if (nickname.length === 0) return null;
  if ([...nickname].length < 2 || [...nickname].length > 20) {
    throw new RequestError(400, "nickname must contain between 2 and 20 characters");
  }
  return nickname;
}

/** Trims the value; an empty string or null clears the field. */
function optionalProfileText(value: unknown, field: string, maximumLength: number): string | null {
  if (value === null) return null;
  if (typeof value !== "string") throw new RequestError(400, `${field} must be a string or null`);
  const text = value.trim();
  if (text.length > maximumLength) {
    throw new RequestError(400, `${field} must contain at most ${maximumLength} characters`);
  }
  return text.length === 0 ? null : text;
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

function validateChatMessageInput(value: unknown): string {
  const body = requireString(requireObject(value).body, "body").trim();
  if (body.length === 0 || body.length > MAX_MESSAGE_LENGTH) {
    throw new RequestError(400, `body must contain between 1 and ${MAX_MESSAGE_LENGTH} characters`);
  }
  return body;
}

function validateReportInput(value: unknown): ReportInput {
  const body = requireObject(value);
  const userId = requireUuid(body.userId, "userId");
  const { reason, details } = validateReportReason(body);
  const conversationId = body.conversationId === undefined || body.conversationId === null
    ? undefined : requireUuid(body.conversationId, "conversationId");
  const context = body.context;
  if (context !== undefined && context !== null && !["chat", "map", "radio", "jam"].includes(context as string)) {
    throw new RequestError(400, "context must be chat, map, radio or jam");
  }
  return {
    userId,
    reason,
    ...(details === undefined ? {} : { details }),
    ...(conversationId === undefined ? {} : { conversationId }),
    ...(context ? { context: context as NonNullable<ReportInput["context"]> } : {})
  };
}

function validateReportReason(body: Record<string, unknown>): { reason: ReportInput["reason"]; details?: string } {
  if (typeof body.reason !== "string" || !REPORT_REASONS.has(body.reason)) {
    throw new RequestError(400, "reason must be spam, harassment, inappropriate or other");
  }
  let details: string | undefined;
  if (body.details !== undefined && body.details !== null) {
    if (typeof body.details !== "string" || body.details.trim().length > 500) {
      throw new RequestError(400, "details must contain at most 500 characters");
    }
    details = body.details.trim() || undefined;
  }
  return { reason: body.reason as ReportInput["reason"], ...(details === undefined ? {} : { details }) };
}

function requireUuid(value: unknown, field: string): string {
  if (typeof value !== "string" || !UUID_PATTERN.test(value)) {
    throw new RequestError(400, `${field} must be a valid UUID`);
  }
  return value;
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
  if (email.length > 254 || (!relaxedAuthForTesting() && !EMAIL_PATTERN.test(email))) {
    throw new RequestError(400, "Email address is invalid");
  }
  return email;
}

function requirePassword(value: unknown): string {
  const password = requireString(value, "password");
  if (password.length < (relaxedAuthForTesting() ? 1 : 8) || password.length > 128) {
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
