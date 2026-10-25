/** Raise when the privacy notice changes; users then have to agree again. */
export const CURRENT_PRIVACY_VERSION = 1;

export interface PrivacyConsent {
  /** Accepted version, null when the user has not agreed yet. */
  version: number | null;
  consentedAt: string | null;
  currentVersion: number;
}

export interface PrivacyOperations {
  getConsent(accessToken: string): Promise<PrivacyConsent>;
  recordConsent(accessToken: string, version: number): Promise<PrivacyConsent>;
  /** Everything stored about the user, as plain JSON. */
  exportData(accessToken: string): Promise<Record<string, unknown>>;
  /** Deletes the account and all its data after checking the password. */
  deleteAccount(accessToken: string, password: string): Promise<void>;
}

export class WrongPasswordError extends Error {}
export class OutdatedConsentVersionError extends Error {}
