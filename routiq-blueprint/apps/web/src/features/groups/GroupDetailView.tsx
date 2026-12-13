"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { RouteMap } from "@/components/RouteMap";
import { SmsTripPassCard } from "@/components/SmsTripPassCard";
import { useAuthToken } from "@/hooks/useAuthToken";
import { useGroupRealtime } from "@/hooks/useGroupRealtime";
import {
  blockStudent,
  cancelGroupParticipation,
  fetchGroup,
  fetchGroupRoute,
  fetchMe,
  startTrip,
  submitReport,
} from "@/lib/api/client";
import type { GroupRouteView, RideGroupDetail, StudentMe } from "@/types/api";

export function GroupDetailView({ groupId }: { groupId: string }) {
  const router = useRouter();
  const { ready, token } = useAuthToken();

  const [me, setMe] = useState<StudentMe | null>(null);
  const [group, setGroup] = useState<RideGroupDetail | null>(null);
  const [routeView, setRouteView] = useState<GroupRouteView | null>(null);
  const [reportReason, setReportReason] = useState("");
  const [reportTargetId, setReportTargetId] = useState("");
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const syncFromRest = useCallback(async () => {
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
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load ride group.");
    }
  }, [token, groupId]);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) return syncFromRest();
    });
    return () => {
      active = false;
    };
  }, [syncFromRest]);

  const realtimeState = useGroupRealtime(token, groupId, () => {
    void syncFromRest();
  });

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading group...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email to view your confirmed ride group.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  const isDriver = Boolean(me && group?.members.some((m) => m.studentId === me.id && m.tripRole === "DRIVER"));

  let parsedCoords = routeView?.coordinatesLngLat ?? null;
  if (!parsedCoords && routeView?.geoJsonLineString) {
    try {
      const geo = JSON.parse(routeView.geoJsonLineString) as { coordinates?: [number, number][] };
      parsedCoords = geo.coordinates ?? null;
    } catch {
      parsedCoords = null;
    }
  }

  async function handleStartTrip() {
    if (!token || !group) return;
    setError(null);
    try {
      await startTrip(token, group.id, crypto.randomUUID());
      router.push(`/trips/${group.id}`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not start trip.");
    }
  }

  async function handleCancel() {
    if (!token || !group) return;
    setError(null);
    try {
      const updated = await cancelGroupParticipation(token, group.id, crypto.randomUUID());
      setGroup(updated);
      setStatusMessage("Participation cancelled.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not cancel.");
    }
  }

  async function handleReportSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (!token || !group || !reportTargetId || !reportReason.trim()) return;
    setError(null);
    try {
      await submitReport(token, {
        subjectStudentId: reportTargetId,
        groupId: group.id,
        reason: reportReason.trim(),
      });
      setReportReason("");
      setStatusMessage("Safety report submitted.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not submit report.");
    }
  }

  async function handleBlock(studentId: string) {
    if (!token) return;
    setError(null);
    try {
      await blockStudent(token, studentId);
      setStatusMessage("Student blocked from future matches.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not block student.");
    }
  }

  return (
    <div className="space-y-5">
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}
      {statusMessage ? (
        <p role="status" className="rounded-xl bg-emerald-50 p-3 text-xs text-emerald-900">
          {statusMessage}
        </p>
      ) : null}

      {group ? (
        <>
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-800">
                {group.status}
              </span>
              <span className="text-xs text-slate-500">Realtime: {realtimeState}</span>
            </div>
            <h2 className="mt-2 text-lg font-bold text-slate-900">
              {group.originLabel} → {group.destinationLabel}
            </h2>
            {group.lockedFarePolicyJson ? (
              <p className="mt-1 text-xs text-emerald-800">
                Locked cost-sharing policy active ({group.lockedFarePolicyJson})
              </p>
            ) : null}
          </div>

          <RouteMap
            origin={{ label: group.originLabel, latitude: group.originLat, longitude: group.originLng }}
            destination={{ label: group.destinationLabel, latitude: group.destLat, longitude: group.destLng }}
            routeCoordinatesLngLat={parsedCoords}
            distanceMeters={routeView?.distanceMeters}
            durationSeconds={routeView?.durationSeconds}
          />

          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="text-base font-semibold text-slate-900">Confirmed members</h3>
            <ul className="mt-3 space-y-2">
              {group.members.map((m) => (
                <li key={m.id} className="flex items-center justify-between rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                  <div>
                    <p className="font-semibold text-slate-900">{m.displayName}</p>
                    <p className="text-xs text-slate-600">
                      {m.tripRole} · {m.memberStatus}
                    </p>
                  </div>
                  {me && m.studentId !== me.id ? (
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => setReportTargetId(m.studentId)}
                        className="rounded-lg border border-slate-300 px-2.5 py-1 text-xs font-medium text-slate-700"
                      >
                        Report
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleBlock(m.studentId)}
                        className="rounded-lg border border-rose-300 px-2.5 py-1 text-xs font-medium text-rose-800"
                      >
                        Block
                      </button>
                    </div>
                  ) : null}
                </li>
              ))}
            </ul>
          </section>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {group.status === "IN_PROGRESS" || group.status === "COMPLETED" ? (
              <Link
                href={`/trips/${group.id}`}
                className="flex min-h-12 items-center justify-center rounded-xl bg-sky-700 px-4 py-3 text-sm font-semibold text-white"
              >
                Open active trip screen
              </Link>
            ) : isDriver && group.status === "CONFIRMED" ? (
              <button
                type="button"
                onClick={handleStartTrip}
                className="min-h-12 rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white"
              >
                Start trip
              </button>
            ) : null}

            {group.status === "CONFIRMED" || group.status === "IN_PROGRESS" ? (
              <button
                type="button"
                onClick={handleCancel}
                className="min-h-12 rounded-xl border border-rose-300 px-4 py-3 text-sm font-semibold text-rose-800"
              >
                {isDriver ? "Cancel group" : "Leave trip"}
              </button>
            ) : null}
          </div>

          {token ? <SmsTripPassCard token={token} groupId={group.id} groupStatus={group.status} /> : null}

          {reportTargetId ? (
            <form onSubmit={handleReportSubmit} className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4">
              <p className="text-sm font-semibold text-slate-900">Submit safety report</p>
              <input
                value={reportReason}
                onChange={(e) => setReportReason(e.target.value)}
                placeholder="Reason (e.g. No-show or unsafe behavior)"
                className="min-h-11 w-full rounded-xl border border-slate-300 px-3 text-sm"
              />
              <button type="submit" className="min-h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white">
                Send report
              </button>
            </form>
          ) : null}
        </>
      ) : null}
    </div>
  );
}
