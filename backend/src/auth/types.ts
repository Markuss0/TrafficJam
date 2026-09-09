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
}

export interface AuthResult {
  user: AuthenticatedUser;
  accessToken: string;
  expiresAt: string;
}

export interface UpdateProfileInput {
  username?: string;
  visibilityEnabled?: boolean;
}

export interface AuthOperations {
  register(input: RegisterInput): Promise<AuthResult>;
  login(input: LoginInput): Promise<AuthResult>;
  getProfile(accessToken: string): Promise<AuthenticatedUser>;
  updateProfile(accessToken: string, input: UpdateProfileInput): Promise<AuthenticatedUser>;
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
