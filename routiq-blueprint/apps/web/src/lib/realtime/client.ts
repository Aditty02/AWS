export type RealtimeConnectionState = "disconnected" | "connecting" | "connected" | "reconnecting";

export interface GroupRealtimeEvent {
  type:
    | "RIDE_MEMBER_ACCEPTED"
    | "MEMBER_CANCELLED"
    | "GROUP_CANCELLED"
    | "MEMBER_NO_SHOW"
    | "PICKUP_CHANGED"
    | "TRIP_STARTED"
    | "MEMBER_PICKED_UP"
    | "MEMBER_DROPPED_OFF"
    | "LOCATION_UPDATED"
    | "LOCATION_SHARING_STOPPED"
    | "ROUTE_DEVIATION_REVIEW"
    | "TRIP_COMPLETED";
  sequence: number;
  groupId: string;
  timestamp?: string;
  data?: Record<string, unknown>;
}

/**
 * WebSocket events are delivery hints only; callers must refetch authoritative REST state
 * on reconnect or when a sequence gap is observed.
 */
export function hasSequenceGap(previousSeq: number | null, nextSeq: number): boolean {
  if (previousSeq === null) {
    return false;
  }
  return nextSeq !== previousSeq + 1;
}

export function buildStompConnectFrame(token: string): string {
  return `CONNECT\naccept-version:1.2\nAuthorization:Bearer ${token}\n\n\0`;
}

export function buildStompSubscribeFrame(id: string, destination: string): string {
  return `SUBSCRIBE\nid:${id}\ndestination:${destination}\n\n\0`;
}

export function parseStompMessageFrames(rawChunk: string): { command: string; body: string }[] {
  return rawChunk
    .split("\0")
    .map((frame) => frame.trim())
    .filter((frame) => frame.length > 0)
    .map((frame) => {
      const splitIdx = frame.indexOf("\n\n");
      const headerPart = splitIdx >= 0 ? frame.slice(0, splitIdx) : frame;
      const body = splitIdx >= 0 ? frame.slice(splitIdx + 2) : "";
      const command = headerPart.split("\n")[0]?.trim() || "";
      return { command, body };
    });
}
