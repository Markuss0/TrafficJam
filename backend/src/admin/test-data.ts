import type { Pool } from "pg";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { NotAdminError } from "../moderation/service.js";
import type { ReportPhotoStore } from "../reports/photo-store.js";
import type { VoiceStore } from "../voice/store.js";

/**
 * Test accounts are recognised by their e-mail domain: "Ohne Anmeldung starten" (test-…),
 * the jam seed (jam-seed-N) and the radio test driver all use "@trafficjam.test".
 */
export const TEST_EMAIL_DOMAIN = "@trafficjam.test";

export function isTestEmail(email: string): boolean {
  return email.trim().toLowerCase().endsWith(TEST_EMAIL_DOMAIN);
}

export interface TestDataSummary {
  accounts: number;
  /** Up to 20 names, so the admin sees who would be removed. */
  usernames: string[];
  reports: number;
  chats: number;
  groupMessages: number;
  /** Jam groups whose members were all test accounts. */
  groups: number;
}

// Test accounts, never the admin who asks and never an admin address (admins may use a test address).
const TEST_USERS = `SELECT u.id FROM users u
  WHERE lower(u.email) LIKE '%' || $1 AND u.id <> $2 AND NOT (lower(u.email) = ANY($3::text[]))`;

const SUMMARY_SQL = `
  WITH test_users AS (${TEST_USERS})
  SELECT
    (SELECT count(*) FROM test_users)::int AS accounts,
    (SELECT coalesce(array_agg(username ORDER BY username), '{}') FROM (
       SELECT p.username FROM profiles p JOIN test_users t ON t.id = p.user_id ORDER BY p.username LIMIT 20
     ) names) AS usernames,
    (SELECT count(*) FROM traffic_reports r JOIN test_users t ON t.id = r.reporter_user_id)::int AS reports,
    (SELECT count(*) FROM conversations c
       WHERE c.user_low_id IN (SELECT id FROM test_users) OR c.user_high_id IN (SELECT id FROM test_users))::int AS chats,
    (SELECT count(*) FROM jam_group_messages m JOIN test_users t ON t.id = m.sender_user_id)::int AS group_messages,
    (SELECT count(*) FROM jam_groups g
       WHERE EXISTS (SELECT 1 FROM jam_group_members gm WHERE gm.group_id = g.id)
         AND NOT EXISTS (SELECT 1 FROM jam_group_members gm WHERE gm.group_id = g.id
                         AND gm.user_id NOT IN (SELECT id FROM test_users)))::int AS groups`;

interface SummaryRow {
  accounts: number;
  usernames: string[];
  reports: number;
  chats: number;
  group_messages: number;
  groups: number;
}

/** Admin tool: shows and removes test accounts with everything that belongs to them. */
export class TestDataService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: Pick<AuthOperations, "getProfile">,
    private readonly adminEmails: readonly string[],
    private readonly voiceStore?: Pick<VoiceStore, "remove">,
    private readonly photoStore?: Pick<ReportPhotoStore, "remove">
  ) {}

  async preview(accessToken: string): Promise<TestDataSummary> {
    const admin = await this.requireAdmin(accessToken);
    return this.summary(admin.id);
  }

  /** Deletes the test accounts; returns what was removed. */
  async remove(accessToken: string): Promise<TestDataSummary> {
    const admin = await this.requireAdmin(accessToken);
    const removed = await this.summary(admin.id);
    if (removed.accounts === 0) return removed;

    const files = await this.pool.query<{ voice: string | null; photo: string | null }>(
      `WITH test_users AS (${TEST_USERS})
       SELECT m.voice_file AS voice, NULL AS photo FROM messages m JOIN conversations c ON c.id = m.conversation_id
         WHERE m.voice_file IS NOT NULL
           AND (c.user_low_id IN (SELECT id FROM test_users) OR c.user_high_id IN (SELECT id FROM test_users))
       UNION ALL
       SELECT voice_file, NULL FROM jam_group_messages
         WHERE voice_file IS NOT NULL AND sender_user_id IN (SELECT id FROM test_users)
       UNION ALL
       SELECT NULL, photo_file FROM traffic_reports
         WHERE photo_file IS NOT NULL AND reporter_user_id IN (SELECT id FROM test_users)`,
      [TEST_EMAIL_DOMAIN, admin.id, this.adminEmails]
    );

    // Groups of test accounts only go first (their messages and members cascade).
    await this.pool.query(
      `WITH test_users AS (${TEST_USERS})
       DELETE FROM jam_groups g
       WHERE EXISTS (SELECT 1 FROM jam_group_members gm WHERE gm.group_id = g.id)
         AND NOT EXISTS (SELECT 1 FROM jam_group_members gm WHERE gm.group_id = g.id
                         AND gm.user_id NOT IN (SELECT id FROM test_users))`,
      [TEST_EMAIL_DOMAIN, admin.id, this.adminEmails]
    );
    // Every table references users with ON DELETE CASCADE (see PrivacyService.deleteAccount).
    await this.pool.query(`DELETE FROM users WHERE id IN (${TEST_USERS})`, [TEST_EMAIL_DOMAIN, admin.id, this.adminEmails]);

    for (const row of files.rows) {
      await removeQuietly(row.voice, this.voiceStore);
      await removeQuietly(row.photo, this.photoStore);
    }
    return removed;
  }

  private async summary(adminId: string): Promise<TestDataSummary> {
    const row = (await this.pool.query<SummaryRow>(SUMMARY_SQL, [TEST_EMAIL_DOMAIN, adminId, this.adminEmails])).rows[0];
    return {
      accounts: row?.accounts ?? 0,
      usernames: row?.usernames ?? [],
      reports: row?.reports ?? 0,
      chats: row?.chats ?? 0,
      groupMessages: row?.group_messages ?? 0,
      groups: row?.groups ?? 0
    };
  }

  private async requireAdmin(accessToken: string): Promise<AuthenticatedUser> {
    const user = await this.auth.getProfile(accessToken);
    if (!this.adminEmails.includes(user.email.toLowerCase())) throw new NotAdminError("Admin only");
    return user;
  }
}

async function removeQuietly(file: string | null, store?: { remove(file: string): Promise<void> }): Promise<void> {
  if (!file || !store) return;
  try {
    await store.remove(file);
  } catch (error) {
    // The hourly cleanup jobs remove leftover files later.
    console.error("Could not remove file of a test account", error);
  }
}
