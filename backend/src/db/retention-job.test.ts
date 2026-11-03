import assert from "node:assert/strict";
import { test } from "node:test";
import { CHAT_RETENTION, MODERATION_RETENTION, RetentionJob } from "./retention-job.js";

test("old chats, requests, user reports and strikes are deleted after 12 months", async () => {
  const queries: string[] = [];
  const pool = {
    query: async (sql: string) => {
      queries.push(sql.replace(/\s+/g, " "));
      return { rows: [], rowCount: 2 };
    }
  };
  const result = await new RetentionJob(pool as never).runNow();

  assert.equal(CHAT_RETENTION, "12 months");
  assert.equal(MODERATION_RETENTION, "12 months");
  assert.deepEqual(result, { conversations: 2, requests: 2, reports: 2, strikes: 2 });
  assert.match(queries[0]!, /DELETE FROM conversations WHERE COALESCE\(last_message_at, created_at\) < now\(\) - interval '12 months'/);
  assert.match(queries[1]!, /DELETE FROM message_requests WHERE created_at < now\(\) - interval '12 months'/);
  assert.match(queries[2]!, /DELETE FROM user_reports WHERE created_at < now\(\) - interval '12 months'/);
  assert.match(queries[3]!, /DELETE FROM user_strikes WHERE created_at < now\(\) - interval '12 months'/);
  // Nothing else is touched (accounts, profiles, jam groups have their own rules).
  assert.equal(queries.length, 4);
});
