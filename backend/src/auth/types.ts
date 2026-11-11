export type VehicleType = "car" | "truck" | "motorcycle";
export const VEHICLE_TYPES: readonly VehicleType[] = ["car", "truck", "motorcycle"];

export interface RegisterInput {
  email: string;
  username: string;
  password: string;
  /** Defaults to "car". */
  vehicleType?: VehicleType;
  /** "I am at least 16 years old" – required for new accounts. */
  ageConfirmed: true;
}

export interface LoginInput {
  email: string;
  password: string;
}

export interface AuthenticatedUser {
  id: string;
  email: string;
  username: string;
  /** Optional name shown to others instead of the username. */
  nickname: string | null;
  /** Nickname, or the username when no nickname is set. */
  displayName: string;
  visibilityEnabled: boolean;
  nearbyRadiusMeters: number;
  chatRequestsEnabled: boolean;
  car: string | null;
  /** German licence plate district code such as "M" or "HH". */
  plateDistrict: string | null;
  statusText: string | null;
  /** Set while the user is muted after strikes (ISO time). */
  mutedUntil: string | null;
  /** ISO 639-1 codes, at most 6 ("Ich spreche"). */
  spokenLanguages: string[];
  /** PKW, LKW or Motorrad; "car" when not set. */
  vehicleType?: VehicleType;
}

export interface AuthResult {
  user: AuthenticatedUser;
  accessToken: string;
  expiresAt: string;
}

export interface UpdateProfileInput {
  username?: string;
  /** null clears the nickname. */
  nickname?: string | null;
  spokenLanguages?: string[];
  vehicleType?: VehicleType;
  visibilityEnabled?: boolean;
  nearbyRadiusMeters?: number;
  chatRequestsEnabled?: boolean;
  /** null clears the field. */
  car?: string | null;
  plateDistrict?: string | null;
  statusText?: string | null;
}

export interface ProfileImage {
  data: Buffer;
  mimeType: string;
}

export interface DriverLocationInput {
  latitude: number;
  longitude: number;
  accuracyMeters: number;
  speedMetersPerSecond?: number;
  bearingDegrees?: number;
  motionState: "stationary" | "driving";
  measuredAt: string;
}

export interface NearbyDriver {
  id: string;
  username: string;
  latitude: number;
  longitude: number;
  approximateDistanceMeters: number;
  bearingDegrees: number | null;
  motionState: "stationary" | "driving";
  /** False when the last position is older than 90 seconds (still listed for a few minutes). */
  online: boolean;
  chatRequestsEnabled: boolean;
  car: string | null;
  plateDistrict: string | null;
  statusText: string | null;
  spokenLanguages: string[];
  updatedAt: string;
  vehicleType?: VehicleType;
  /** Small mark on the map, from ten ratings on. */
  ratingBadge?: "trusted" | "warning" | null;
}

export interface MessageRequest {
  id: string;
  recipientUserId: string;
  status: "pending";
  createdAt: string;
}

export interface AuthOperations {
  register(input: RegisterInput): Promise<AuthResult>;
  login(input: LoginInput): Promise<AuthResult>;
  getProfile(accessToken: string): Promise<AuthenticatedUser>;
  updateProfile(accessToken: string, input: UpdateProfileInput): Promise<AuthenticatedUser>;
  getProfileImage(accessToken: string): Promise<ProfileImage | null>;
  updateProfileImage(accessToken: string, image: ProfileImage): Promise<void>;
  deleteProfileImage(accessToken: string): Promise<void>;
  updateLocation(accessToken: string, input: DriverLocationInput): Promise<void>;
  deleteLocation(accessToken: string): Promise<void>;
  getNearbyDrivers(accessToken: string): Promise<NearbyDriver[]>;
  sendMessageRequest(accessToken: string, recipientUserId: string): Promise<MessageRequest>;
  registerPushToken(accessToken: string, token: string, platform: "android" | "ios"): Promise<void>;
  deletePushToken(accessToken: string, token: string): Promise<void>;
  logout(accessToken: string): Promise<void>;
}

export type RegistrationConflictField = "email" | "username";

export class RegistrationConflictError extends Error {
  constructor(readonly field: RegistrationConflictField) {
    super(`${field} already in use`);
  }
}
export class InvalidCredentialsError extends Error {}
/** The account was locked by the admin. */
export class AccountBannedError extends Error {}
export class UnauthorizedError extends Error {}
export class ProfileConflictError extends Error {}
export class PendingMessageRequestError extends Error {}
export class DriverNotAvailableError extends Error {}
export class ChatRequestsDisabledError extends Error {}
