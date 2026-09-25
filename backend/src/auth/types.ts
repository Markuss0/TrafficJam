export interface RegisterInput {
  email: string;
  username: string;
  password: string;
}

export interface LoginInput {
  email: string;
  password: string;
}

export interface AuthenticatedUser {
  id: string;
  email: string;
  username: string;
  visibilityEnabled: boolean;
  nearbyRadiusMeters: 250 | 500 | 1000;
}

export interface AuthResult {
  user: AuthenticatedUser;
  accessToken: string;
  expiresAt: string;
}

export interface UpdateProfileInput {
  username?: string;
  visibilityEnabled?: boolean;
  nearbyRadiusMeters?: 250 | 500 | 1000;
}

export interface ProfileImage {
  data: Buffer;
  mimeType: string;
}

export interface AuthOperations {
  register(input: RegisterInput): Promise<AuthResult>;
  login(input: LoginInput): Promise<AuthResult>;
  getProfile(accessToken: string): Promise<AuthenticatedUser>;
  updateProfile(accessToken: string, input: UpdateProfileInput): Promise<AuthenticatedUser>;
  getProfileImage(accessToken: string): Promise<ProfileImage | null>;
  updateProfileImage(accessToken: string, image: ProfileImage): Promise<void>;
  deleteProfileImage(accessToken: string): Promise<void>;
  logout(accessToken: string): Promise<void>;
}

export type RegistrationConflictField = "email" | "username";

export class RegistrationConflictError extends Error {
  constructor(readonly field: RegistrationConflictField) {
    super(`${field} already in use`);
  }
}
export class InvalidCredentialsError extends Error {}
export class UnauthorizedError extends Error {}
export class ProfileConflictError extends Error {}
