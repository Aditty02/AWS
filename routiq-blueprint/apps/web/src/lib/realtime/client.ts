export type RealtimeConnectionState = "disconnected" | "connecting" | "connected" | "reconnecting";

export interface GroupRealtimeEvent {
  type:
    | "RIDE_MEMBER_ACCEPTED"
    | "PICKUP_CHANGED"
    | "TRIP_STARTED"
    | "LOCATION_UPDATED"
    | "ROUTE_DEVIATION_REVIEW"
    | "TRIP_COMPLETED";
  sequence: number;
  groupId: string;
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
