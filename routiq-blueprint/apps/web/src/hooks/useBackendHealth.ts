"use client";

import { useEffect, useState } from "react";
import { fetchBackendHealth } from "@/lib/api/client";
import type { HealthResponse } from "@/types/api";

export type HealthState =
  | { status: "loading" }
  | { status: "ok"; data: HealthResponse }
  | { status: "error"; message: string };

export function useBackendHealth(): HealthState {
  const [state, setState] = useState<HealthState>({ status: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    fetchBackendHealth(controller.signal)
      .then((data) => setState({ status: "ok", data }))
      .catch((err: unknown) => {
        if (controller.signal.aborted) {
          return;
        }
        const message = err instanceof Error ? err.message : "Backend unreachable";
        setState({ status: "error", message });
      });

    return () => controller.abort();
  }, []);

  return state;
}
