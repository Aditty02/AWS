"use client";

import { useEffect, useRef, useState } from "react";
import { getPublicEnv } from "@/lib/env";
import {
  buildStompConnectFrame,
  buildStompSubscribeFrame,
  hasSequenceGap,
  parseStompMessageFrames,
  type GroupRealtimeEvent,
  type RealtimeConnectionState,
} from "@/lib/realtime/client";

/**
 * Connects to Spring STOMP WebSocket `/ws` and subscribes to `/topic/groups/{groupId}`.
 * Automatically triggers authoritative REST resync on reconnect or sequence gaps.
 */
export function useGroupRealtime(
  token: string | null,
  groupId: string | null,
  onSyncNeeded: () => void
): RealtimeConnectionState {
  const [connState, setConnState] = useState<RealtimeConnectionState>("disconnected");
  const lastSeqRef = useRef<number | null>(null);
  const syncCallbackRef = useRef(onSyncNeeded);

  useEffect(() => {
    syncCallbackRef.current = onSyncNeeded;
  }, [onSyncNeeded]);

  useEffect(() => {
    if (!token || !groupId) {
      return;
    }

    let closedByUser = false;
    let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
    let socket: WebSocket | null = null;

    function wsUrl(): string {
      const { apiBaseUrl } = getPublicEnv();
      const base = apiBaseUrl.replace(/\/api\/v1$/, "").replace(/^http/, "ws");
      return `${base}/ws`;
    }

    function connect() {
      if (closedByUser || !token || !groupId) {
        return;
      }
      setConnState((prev) => (prev === "disconnected" ? "connecting" : "reconnecting"));
      socket = new WebSocket(wsUrl());

      socket.onopen = () => {
        socket?.send(buildStompConnectFrame(token));
      };

      socket.onmessage = (event) => {
        const frames = parseStompMessageFrames(String(event.data));
        for (const frame of frames) {
          if (frame.command === "CONNECTED") {
            setConnState("connected");
            socket?.send(buildStompSubscribeFrame(`sub-${groupId}`, `/topic/groups/${groupId}`));
            syncCallbackRef.current();
          } else if (frame.command === "MESSAGE" && frame.body) {
            try {
              const payload = JSON.parse(frame.body) as GroupRealtimeEvent;
              if (hasSequenceGap(lastSeqRef.current, payload.sequence)) {
                syncCallbackRef.current();
              } else {
                syncCallbackRef.current();
              }
              lastSeqRef.current = payload.sequence;
            } catch {
              // Ignore malformed frames; REST resync remains authoritative.
            }
          }
        }
      };

      socket.onclose = () => {
        if (closedByUser) {
          setConnState("disconnected");
          return;
        }
        setConnState("reconnecting");
        reconnectTimer = setTimeout(connect, 3000);
      };
    }

    connect();
    return () => {
      closedByUser = true;
      if (reconnectTimer) clearTimeout(reconnectTimer);
      socket?.close();
    };
  }, [token, groupId]);

  return connState;
}
