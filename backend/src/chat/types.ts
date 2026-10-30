export interface ChatUser {
  id: string;
  username: string;
}

export interface MessageRequestSummary {
  id: string;
  otherUser: ChatUser;
  status: "pending" | "accepted" | "rejected" | "cancelled";
  createdAt: string;
}

export interface MessageRequestLists {
  incoming: MessageRequestSummary[];
  outgoing: MessageRequestSummary[];
}

export interface ChatMessage {
  id: string;
  conversationId: string;
  senderUserId: string;
  body: string;
  /** "system" messages are written by the server, e.g. game results. */
  kind: "text" | "system" | "voice";
  /** Voice messages only; the audio is served by GET /voice/:messageId. */
  voiceDurationMs: number | null;
  /** System messages: code and arguments so the app can show them in its own language. */
  systemCode?: string | null;
  systemArgs?: Record<string, string> | null;
  createdAt: string;
}

export interface ConversationSummary {
  id: string;
  otherUser: ChatUser;
  createdAt: string;
  lastMessage: ChatMessage | null;
  /** Messages from the other user that arrived after this user last opened the chat. */
  unreadCount: number;
}

export interface MessageRequestResponse {
  request: MessageRequestSummary;
  conversation: ConversationSummary | null;
}

export interface MessagePage {
  messages: ChatMessage[];
  nextBefore: string | null;
}

export type ReportReason = "spam" | "harassment" | "inappropriate" | "other";

export interface ReportInput {
  userId: string;
  reason: ReportReason;
  details?: string;
  conversationId?: string;
  /** Where the report was made. */
  context?: "chat" | "map" | "radio" | "jam";
}

export interface ChatOperations {
  listMessageRequests(accessToken: string): Promise<MessageRequestLists>;
  respondToMessageRequest(
    accessToken: string,
    requestId: string,
    accept: boolean
  ): Promise<MessageRequestResponse>;
  listConversations(accessToken: string): Promise<ConversationSummary[]>;
  getMessages(
    accessToken: string,
    conversationId: string,
    options: { before?: string; limit: number }
  ): Promise<MessagePage>;
  sendMessage(accessToken: string, conversationId: string, body: string): Promise<ChatMessage>;
  markConversationRead(accessToken: string, conversationId: string): Promise<void>;
  sendVoiceMessage(accessToken: string, conversationId: string, audio: Buffer, durationMs: number): Promise<ChatMessage>;
  /** Audio of a voice message the user may read, or null when there is none. */
  getVoice(accessToken: string, messageId: string): Promise<Buffer | null>;
  blockUser(accessToken: string, userId: string): Promise<void>;
  listBlockedUsers(accessToken: string): Promise<ChatUser[]>;
  unblockUser(accessToken: string, userId: string): Promise<void>;
  reportUser(accessToken: string, input: ReportInput): Promise<{ id: string }>;
}

export class NotFoundError extends Error {}
export class BlockedError extends Error {}
export class RequestAlreadyHandledError extends Error {}
export class InvalidTargetError extends Error {}
