import { EventEmitter } from "node:events";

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

export class RealtimeEventBus {
  private readonly emitter = new EventEmitter();

  publishMessageRequestCreated(event: MessageRequestCreatedEvent): void {
    this.emitter.emit("message-request-created", event);
  }

  onMessageRequestCreated(listener: (event: MessageRequestCreatedEvent) => void): () => void {
    this.emitter.on("message-request-created", listener);
    return () => this.emitter.off("message-request-created", listener);
  }
}
