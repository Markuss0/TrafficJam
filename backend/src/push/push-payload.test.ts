import assert from "node:assert/strict";
import test from "node:test";
import { buildPushMessage, messagePreview } from "./push-notification-service.js";

test("push messages are data-only so the app can build Android Auto notifications", () => {
  const message = buildPushMessage(["token-1"], {
    title: "Lena",
    body: "Hallo",
    data: { type: "new_message", conversationId: "c-1" }
  });
  assert.equal("notification" in message, false);
  assert.deepEqual(message.data, { type: "new_message", conversationId: "c-1", title: "Lena", body: "Hallo" });
  assert.equal(message.android.priority, "high");
});

test("voice messages are announced as text, long texts are shortened", () => {
  assert.equal(messagePreview("voice", "🎤 Sprachnachricht", "Lena"), "🎤 Sprachnachricht von Lena – am Handy anhören");
  assert.equal(messagePreview("text", "kurz", "Lena"), "kurz");
  const long = messagePreview("text", "x".repeat(150), "Lena");
  assert.equal(long.length, 100);
  assert.ok(long.endsWith("…"));
});
