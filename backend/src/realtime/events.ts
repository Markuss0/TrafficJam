import { EventEmitter } from "node:events";
import type { ChatMessage } from "../chat/types.js";
import type { Game } from "../games/types.js";

export interface IncomingMessageRequest {
  id: string;
  senderUserId: string;
  senderUsername: string;
  status: "pending";
  createdAt: string;
}

export interface MessageRequestCreatedEvent {
  recipientUserId: string;
  request: IncomingMessageRequest;
}

export interface RespondedMessageRequest {
  id: string;
  recipientUserId: string;
  recipientUsername: string;
  status: "accepted" | "rejected";
  conversationId: string | null;
}

export interface MessageRequestRespondedEvent {
  senderUserId: string;
  request: RespondedMessageRequest;
}

export interface MessageCreatedEvent {
  recipientUserId: string;
  senderUsername: string;
  message: ChatMessage;
}

export interface GameUpdatedEvent {
  game: Game;
  actorUsername: string;
  /** True only for the initial invitation, which also triggers a push notification. */
  invited: boolean;
}

export class RealtimeEventBus {
  private readonly emitter = new EventEmitter();

  publishMessageRequestCreated(event: MessageRequestCreatedEvent): void {
    this.emitter.emit("message-request-created", event);
  }

  onMessageRequestCreated(listener: (event: MessageRequestCreatedEvent) => void): () => void {
    this.emitter.on("message-request-created", listener);
    return () => this.emitter.off("message-request-created", listener);
  }

  publishMessageRequestResponded(event: MessageRequestRespondedEvent): void {
    this.emitter.emit("message-request-responded", event);
  }

  onMessageRequestResponded(listener: (event: MessageRequestRespondedEvent) => void): () => void {
    this.emitter.on("message-request-responded", listener);
    return () => this.emitter.off("message-request-responded", listener);
  }

  publishMessageCreated(event: MessageCreatedEvent): void {
    this.emitter.emit("message-created", event);
  }

  onMessageCreated(listener: (event: MessageCreatedEvent) => void): () => void {
    this.emitter.on("message-created", listener);
    return () => this.emitter.off("message-created", listener);
  }

  publishGameUpdated(event: GameUpdatedEvent): void {
    this.emitter.emit("game-updated", event);
  }

  onGameUpdated(listener: (event: GameUpdatedEvent) => void): () => void {
    this.emitter.on("game-updated", listener);
    return () => this.emitter.off("game-updated", listener);
  }
}
