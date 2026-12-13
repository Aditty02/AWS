"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { LocationNotice } from "@/components/LocationNotice";
import { RouteMap } from "@/components/RouteMap";
import { SmsTripPassCard } from "@/components/SmsTripPassCard";
import { useAuthToken } from "@/hooks/useAuthToken";
import { useGroupRealtime } from "@/hooks/useGroupRealtime";
import {
  completeTrip,
  dismissRouteDeviation,
  fetchGroup,
  fetchGroupRoute,
  fetchLatestLocations,
  fetchMe,
  fetchSafeArrival,
  markMemberDropoff,
  markMemberPickup,
  respondSafeArrival,
  stopLocationSharing,
  submitLocationPing,
} from "@/lib/api/client";
import type {
  GroupRouteView,
  MemberLocationView,
  RideGroupDetail,
  SafetyCheckin,
  StudentMe,
} from "@/types/api";

const MIN_PING_INTERVAL_MS = 5000;
const MIN_PING_DISTANCE_M = 15;

function haversineMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const earthRadius = 6371000;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLon = ((lon2 - lon1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos((lat1 * Math.PI) / 180) *
      Math.cos((lat2 * Math.PI) / 180) *
      Math.sin(dLon / 2) *
      Math.sin(dLon / 2);
  return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function ActiveTripView({ groupId }: { groupId: string }) {
  const { ready, token } = useAuthToken();

  const [me, setMe] = useState<StudentMe | null>(null);
  const [group, setGroup] = useState<RideGroupDetail | null>(null);
  const [routeView, setRouteView] = useState<GroupRouteView | null>(null);
  const [locations, setLocations] = useState<MemberLocationView[]>([]);
  const [checkin, setCheckin] = useState<SafetyCheckin | null>(null);

  const [sharingActive, setSharingActive] = useState(false);
  const [tabVisible, setTabVisible] = useState(true);
  const [lastPingStatus, setLastPingStatus] = useState<string>("Sharing off");
  const [error, setError] = useState<string | null>(null);

  const watchIdRef = useRef<number | null>(null);
  const seqRef = useRef(0);
  const lastSentRef = useRef<{ lat: number; lng: number; time: number } | null>(null);

  const syncTripState = useCallback(async () => {
    if (!token) return;
    try {
      const [meRes, groupRes, routeRes] = await Promise.all([
        fetchMe(token),
        fetchGroup(token, groupId),
        fetchGroupRoute(token, groupId).catch(() => null),
      ]);
      setMe(meRes);
      setGroup(groupRes);
      setRouteView(routeRes);

      if (groupRes.status === "IN_PROGRESS") {
        const latest = await fetchLatestLocations(token, groupId).catch(() => []);
        setLocations(latest);
      } else if (groupRes.status === "COMPLETED") {
        const safeRes = await fetchSafeArrival(token, groupId).catch(() => null);
        setCheckin(safeRes);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load active trip.");
    }
  }, [token, groupId]);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) return syncTripState();
    });
    return () => {
      active = false;
    };
  }, [syncTripState]);

  useEffect(() => {
    function handleVisibility() {
      const visible = document.visibilityState === "visible";
      setTabVisible(visible);
      if (visible) {
        void syncTripState();
      }
    }
    document.addEventListener("visibilitychange", handleVisibility);
    return () => {
      document.removeEventListener("visibilitychange", handleVisibility);
    };
  }, [syncTripState]);

  useEffect(() => {
    if (!token || group?.status !== "IN_PROGRESS") {
      return;
    }
    const timer = setInterval(() => {
      if (document.visibilityState === "visible") {
        void syncTripState();
      }
    }, 10000);
    return () => clearInterval(timer);
  }, [token, group?.status, syncTripState]);

  useEffect(() => {
    return () => {
      if (watchIdRef.current !== null && "geolocation" in navigator) {
        navigator.geolocation.clearWatch(watchIdRef.current);
      }
    };
  }, []);

  const realtimeState = useGroupRealtime(token, groupId, () => {
    void syncTripState();
  });

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading trip...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email to access the active trip.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  const isDriver = Boolean(me && group?.members.some((m) => m.studentId === me.id && m.tripRole === "DRIVER"));

  function startForegroundSharing() {
    if (!token || !group || group.status !== "IN_PROGRESS") return;
    if (!("geolocation" in navigator)) {
      setError("Browser geolocation is not supported on this device.");
      return;
    }
    setError(null);
    setSharingActive(true);
    setLastPingStatus("Requesting foreground GPS fix...");

    watchIdRef.current = navigator.geolocation.watchPosition(
      async (pos) => {
        const now = Date.now();
        const prev = lastSentRef.current;
        const lat = pos.coords.latitude;
        const lng = pos.coords.longitude;
        if (prev) {
          const elapsed = now - prev.time;
          const moved = haversineMeters(prev.lat, prev.lng, lat, lng);
          if (elapsed < MIN_PING_INTERVAL_MS && moved < MIN_PING_DISTANCE_M) {
            return;
          }
        }
        seqRef.current += 1;
        lastSentRef.current = { lat, lng, time: now };
        try {
          const receipt = await submitLocationPing(token, group.id, {
            latitude: lat,
            longitude: lng,
            accuracyMeters: Math.max(0, pos.coords.accuracy || 25),
            sequenceNumber: seqRef.current,
            recordedAt: new Date(pos.timestamp || now).toISOString(),
          });
          setLastPingStatus(
            `${receipt.freshness}${receipt.withinPickupGeofence ? " · At pickup geofence" : ""} (±${Math.round(pos.coords.accuracy)}m)`
          );
          await syncTripState();
        } catch (err: unknown) {
          setLastPingStatus(err instanceof Error ? err.message : "Ping upload failed");
        }
      },
      (geoErr) => {
        setSharingActive(false);
        setLastPingStatus(`Location permission/fix unavailable: ${geoErr.message}`);
      },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 10000 }
    );
  }

  async function stopSharing() {
    if (watchIdRef.current !== null && "geolocation" in navigator) {
      navigator.geolocation.clearWatch(watchIdRef.current);
      watchIdRef.current = null;
    }
    setSharingActive(false);
    setLastPingStatus("Sharing paused");
    if (token && group) {
      await stopLocationSharing(token, group.id).catch(() => undefined);
      await syncTripState();
    }
  }

  async function handleCompleteTrip() {
    if (!token || !group) return;
    await stopSharing();
    try {
      const updated = await completeTrip(token, group.id, crypto.randomUUID());
      setGroup(updated);
      const safeRes = await fetchSafeArrival(token, group.id).catch(() => null);
      setCheckin(safeRes);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not complete trip.");
    }
  }

  async function handleSafeArrival() {
    if (!token || !group) return;
    try {
      const res = await respondSafeArrival(token, group.id, "SAFE_CONFIRMED");
      setCheckin(res);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not record safe arrival.");
    }
  }

  const liveMarkers = locations
    .filter((l) => l.sharingEnabled && l.latitude !== null && l.longitude !== null)
    .map((l) => ({
      label: `${l.displayName} (${l.freshness})`,
      latitude: l.latitude as number,
      longitude: l.longitude as number,
      color: l.freshness === "LIVE" ? "#059669" : "#d97706",
    }));

  let parsedCoords = routeView?.coordinatesLngLat ?? null;
  if (!parsedCoords && routeView?.geoJsonLineString) {
    try {
      const geo = JSON.parse(routeView.geoJsonLineString) as { coordinates?: [number, number][] };
      parsedCoords = geo.coordinates ?? null;
    } catch {
      parsedCoords = null;
    }
  }

  return (
    <div className="space-y-5">
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}

      {group ? (
        <>
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="rounded-full bg-slate-900 px-2.5 py-0.5 text-xs font-semibold text-white">
                {group.status}
              </span>
              <span className="text-xs text-slate-500">
                Realtime: {realtimeState} · {!tabVisible ? "Tab backgrounded (GPS may pause)" : lastPingStatus}
              </span>
            </div>
            <h2 className="mt-2 text-lg font-bold text-slate-900">
              {group.originLabel} → {group.destinationLabel}
            </h2>
          </div>

          <RouteMap
            origin={{ label: group.originLabel, latitude: group.originLat, longitude: group.originLng }}
            destination={{ label: group.destinationLabel, latitude: group.destLat, longitude: group.destLng }}
            routeCoordinatesLngLat={parsedCoords}
            liveMarkers={liveMarkers}
            distanceMeters={routeView?.distanceMeters}
            durationSeconds={routeView?.durationSeconds}
          />

          {group.deviationAlertActive ? (
            <div
              role="alert"
              className="flex items-center justify-between gap-3 rounded-2xl border border-amber-300 bg-amber-50 p-4 text-xs text-amber-950"
            >
              <div>
                <p className="font-semibold">Route-change check</p>
                <p className="mt-0.5">
                  The current location appears to differ from the planned route. Check the route.
                </p>
              </div>
              <button
                type="button"
                onClick={() => void dismissRouteDeviation(token, group.id).then(() => void syncTripState())}
                className="min-h-10 shrink-0 rounded-lg border border-amber-400 bg-white px-3 py-1.5 font-semibold text-amber-950"
              >
                Dismiss
              </button>
            </div>
          ) : null}

          {group.status === "IN_PROGRESS" ? (
            <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <h3 className="text-base font-semibold text-slate-900">Foreground location sharing</h3>
                <span
                  className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                    !tabVisible
                      ? "bg-amber-100 text-amber-900"
                      : sharingActive
                        ? "bg-emerald-100 text-emerald-800"
                        : "bg-slate-100 text-slate-700"
                  }`}
                >
                  {!tabVisible ? "Paused (background)" : sharingActive ? "Live" : "Off"}
                </span>
              </div>

              {sharingActive ? (
                <button
                  type="button"
                  onClick={() => void stopSharing()}
                  className="min-h-12 w-full rounded-xl border border-rose-300 bg-rose-50 px-4 py-3 text-sm font-semibold text-rose-900"
                >
                  Stop sharing location
                </button>
              ) : (
                <button
                  type="button"
                  onClick={startForegroundSharing}
                  className="min-h-12 w-full rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white"
                >
                  Start foreground location sharing
                </button>
              )}

              {locations.length > 0 ? (
                <ul className="space-y-2 pt-2">
                  {locations.map((loc) => (
                    <li key={loc.studentId} className="flex items-center justify-between rounded-xl bg-slate-50 px-3 py-2 text-xs">
                      <span className="font-semibold text-slate-900">
                        {loc.displayName} ({loc.tripRole})
                      </span>
                      <span className="text-slate-700">
                        {loc.freshness}
                        {loc.accuracyMeters !== null ? ` (±${Math.round(loc.accuracyMeters)}m)` : ""}
                      </span>
                    </li>
                  ))}
                </ul>
              ) : null}
            </section>
          ) : null}

          {isDriver && group.status === "IN_PROGRESS" ? (
            <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <h3 className="text-base font-semibold text-slate-900">Host trip controls</h3>
              <ul className="space-y-2">
                {group.members
                  .filter((m) => m.tripRole === "RIDER" && m.memberStatus !== "CANCELLED")
                  .map((rider) => (
                    <li key={rider.id} className="flex items-center justify-between gap-2 rounded-xl bg-slate-50 p-3 text-xs">
                      <div>
                        <p className="font-semibold text-slate-900">{rider.displayName}</p>
                        <p className="text-slate-600">{rider.memberStatus}</p>
                      </div>
                      <div className="flex gap-2">
                        {rider.memberStatus === "ACCEPTED" ? (
                          <button
                            type="button"
                            onClick={() => void markMemberPickup(token, group.id, rider.id).then(setGroup)}
                            className="min-h-10 rounded-lg bg-slate-900 px-3 py-1.5 font-semibold text-white"
                          >
                            Picked up
                          </button>
                        ) : null}
                        {rider.memberStatus === "PICKED_UP" ? (
                          <button
                            type="button"
                            onClick={() => void markMemberDropoff(token, group.id, rider.id).then(setGroup)}
                            className="min-h-10 rounded-lg bg-sky-700 px-3 py-1.5 font-semibold text-white"
                          >
                            Dropped off
                          </button>
                        ) : null}
                      </div>
                    </li>
                  ))}
              </ul>
              <button
                type="button"
                onClick={() => void handleCompleteTrip()}
                className="min-h-12 w-full rounded-xl bg-emerald-700 px-4 py-3 text-sm font-semibold text-white"
              >
                Complete trip
              </button>
            </section>
          ) : null}

          {group.status === "COMPLETED" ? (
            <section className="space-y-3 rounded-2xl border border-emerald-200 bg-emerald-50 p-5">
              <h3 className="text-base font-semibold text-emerald-950">Safe-arrival check</h3>
              <p className="text-sm text-emerald-900">
                Reached safely? Confirming updates your arrival record. This prompt does not replace emergency services.
              </p>
              {checkin?.outcome === "SAFE_CONFIRMED" ? (
                <p className="text-sm font-semibold text-emerald-800">Arrival confirmed safely.</p>
              ) : checkin?.outcome === "ESCALATED" ? (
                <div className="space-y-2">
                  <p className="text-sm font-semibold text-amber-900">
                    Alert sent to your verified emergency contact because no reply was recorded. You can still confirm safely below.
                  </p>
                  <button
                    type="button"
                    onClick={() => void handleSafeArrival()}
                    className="min-h-12 w-full rounded-xl bg-emerald-800 px-4 py-3 text-sm font-semibold text-white"
                  >
                    Yes, reached safely now
                  </button>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => void handleSafeArrival()}
                  className="min-h-12 w-full rounded-xl bg-emerald-800 px-4 py-3 text-sm font-semibold text-white"
                >
                  Yes, reached safely
                </button>
              )}
            </section>
          ) : null}

          {token ? <SmsTripPassCard token={token} groupId={group.id} groupStatus={group.status} /> : null}

          <LocationNotice />
        </>
      ) : null}
    </div>
  );
}
