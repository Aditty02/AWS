"use client";

import { useBackendHealth } from "@/hooks/useBackendHealth";

export function BackendStatusBanner() {
  const health = useBackendHealth();

  if (health.status === "loading") {
    return (
      <div className="rounded-xl border border-slate-200 bg-white p-4 text-sm text-slate-600">
        Checking Spring Boot API health...
      </div>
    );
  }

  if (health.status === "error") {
    return (
      <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-900">
        <p className="font-semibold">Backend API not reachable</p>
        <p className="mt-1">{health.message}</p>
      </div>
    );
  }

  return (
    <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-950">
      <p className="font-semibold">
        {health.data.service}: {health.data.status}
      </p>
      <p className="mt-1 text-emerald-900">
        Firebase auth enabled: {String(health.data.config.firebaseAuthEnabled)} · Mapbox server token configured:{" "}
        {String(health.data.config.mapboxServerTokenConfigured)} · Location retention:{" "}
        {health.data.config.locationRetentionHours}h
      </p>
    </div>
  );
}
