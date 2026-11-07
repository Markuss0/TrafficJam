import { EventEmitter } from "node:events";
import type { ChatMessage } from "../chat/types.js";
import type { Game } from "../games/types.js";
import type { JamMessage } from "../jams/types.js";
import type { RadioTransmission } from "../radio/service.js";
import type { TrafficReportType } from "../reports/types.js";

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

export interface JamMessageCreatedEvent {
  recipientUserIds: string[];
  message: JamMessage;
}

export interface JamInvitedEvent {
  userId: string;
  groupId: string;
  groupName: string;
  road: string | null;
  placeName: string | null;
}

export interface RouteJamEvent {
  userId: string;
  routeName: string;
  groupId: string;
  road: string | null;
  placeName: string | null;
}

export interface TrafficReportChangedEvent {
  /** Drivers near the report; they reload their reports. */
  recipientUserIds: string[];
  reportId: string;
  /** Set only for a new report (used for the notice in nearby jam groups). */
  created?: {
    type: TrafficReportType;
    text: string | null;
    latitude: number;
    longitude: number;
    reporterUserId: string;
  };
}

export interface RadioTransmissionEvent {
  recipientUserIds: string[];
  transmission: RadioTransmission;
}

/** Tells a user about a new strike (warning or mute). */
export interface ModerationNoticeEvent {
  userId: string;
  strikes: number;
  step: "warning" | "mute_1h" | "mute_24h" | "review";
  mutedUntil: string | null;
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

  publishJamMessageCreated(event: JamMessageCreatedEvent): void {
    this.emitter.emit("jam-message-created", event);
  }

  onJamMessageCreated(listener: (event: JamMessageCreatedEvent) => void): () => void {
    this.emitter.on("jam-message-created", listener);
    return () => this.emitter.off("jam-message-created", listener);
  }

  /** A driver found in a jam is invited to its group. */
  publishJamInvited(event: JamInvitedEvent): void {
    this.emitter.emit("jam-invited", event);
  }

  onJamInvited(listener: (event: JamInvitedEvent) => void): () => void {
    this.emitter.on("jam-invited", listener);
    return () => this.emitter.off("jam-invited", listener);
  }

  /** A jam on a route the driver saved under "Meine Strecken". */
  publishRouteJam(event: RouteJamEvent): void {
    this.emitter.emit("route-jam", event);
  }

  onRouteJam(listener: (event: RouteJamEvent) => void): () => void {
    this.emitter.on("route-jam", listener);
    return () => this.emitter.off("route-jam", listener);
  }

  /** Live only: the audio goes straight to the listeners and is not stored anywhere. */
  publishRadioTransmission(event: RadioTransmissionEvent): void {
    this.emitter.emit("radio-transmission", event);
  }

  onRadioTransmission(listener: (event: RadioTransmissionEvent) => void): () => void {
    this.emitter.on("radio-transmission", listener);
    return () => this.emitter.off("radio-transmission", listener);
  }

  publishModerationNotice(event: ModerationNoticeEvent): void {
    this.emitter.emit("moderation-notice", event);
  }

  onModerationNotice(listener: (event: ModerationNoticeEvent) => void): () => void {
    this.emitter.on("moderation-notice", listener);
    return () => this.emitter.off("moderation-notice", listener);
  }

  publishTrafficReportChanged(event: TrafficReportChangedEvent): void {
    this.emitter.emit("traffic-report-changed", event);
  }

  onTrafficReportChanged(listener: (event: TrafficReportChangedEvent) => void): () => void {
    this.emitter.on("traffic-report-changed", listener);
    return () => this.emitter.off("traffic-report-changed", listener);
  }
}
