"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  createVerifiedPickupPoint,
  fetchAdminReports,
  updateAdminStudentStatus,
} from "@/lib/api/client";
import type { ReportRecord } from "@/types/api";

export function AdminConsoleView() {
  const { ready, token } = useAuthToken();

  const [reports, setReports] = useState<ReportRecord[]>([]);
  const [targetStudentId, setTargetStudentId] = useState("");
  const [targetStatus, setTargetStatus] = useState<"ACTIVE" | "SUSPENDED" | "DEACTIVATED">("SUSPENDED");
  const [reason, setReason] = useState("");

  const [pointName, setPointName] = useState("");
  const [pointLat, setPointLat] = useState("20.3555");
  const [pointLng, setPointLng] = useState("85.8189");
  const [pointSource, setPointSource] = useState("field_survey");
  const [accessNotes, setAccessNotes] = useState("");
  const [activeHours, setActiveHours] = useState("06:00-22:00");

  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    fetchAdminReports(token)
      .then(setReports)
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : "Admin authorization required.");
      });
  }, [token]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading admin console...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with an authorized admin account to access moderation and pickup-point verification.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  async function handleStatusUpdate(event: React.FormEvent) {
    event.preventDefault();
    if (!token || !targetStudentId.trim() || !reason.trim()) return;
    setError(null);
    setStatusMessage(null);
    try {
      await updateAdminStudentStatus(token, targetStudentId.trim(), {
        status: targetStatus,
        reason: reason.trim(),
      });
      setStatusMessage("Student status updated and audited.");
      setReason("");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not update student status.");
    }
  }

  async function handleAddPickupPoint(event: React.FormEvent) {
    event.preventDefault();
    if (!token || !pointName.trim()) return;
    setError(null);
    setStatusMessage(null);
    try {
      const res = await createVerifiedPickupPoint(token, {
        name: pointName.trim(),
        latitude: Number(pointLat),
        longitude: Number(pointLng),
        source: pointSource.trim(),
        accessNotes: accessNotes.trim() || undefined,
        activeHours: activeHours.trim() || undefined,
      });
      setStatusMessage(`Verified pickup point saved (${res.id}).`);
      setPointName("");
      setAccessNotes("");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not add pickup point.");
    }
  }

  return (
    <div className="space-y-6">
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

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Moderation reports ({reports.length})</h2>
        {reports.length === 0 ? (
          <p className="mt-2 text-sm text-slate-600">No open reports.</p>
        ) : (
          <ul className="mt-3 space-y-2">
            {reports.map((r) => (
              <li key={r.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs">
                <p className="font-semibold text-slate-900">
                  {r.reason} · {r.status}
                </p>
                <p className="mt-1 text-slate-600">Subject student ID: {r.subjectStudentId}</p>
                {r.details ? <p className="mt-1 text-slate-700">{r.details}</p> : null}
              </li>
            ))}
          </ul>
        )}
      </section>

      <div className="grid gap-6 md:grid-cols-2">
        <form onSubmit={handleStatusUpdate} className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">Update student status (audited)</h2>
          <input
            required
            value={targetStudentId}
            onChange={(e) => setTargetStudentId(e.target.value)}
            placeholder="Student UUID"
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3 text-sm"
          />
          <select
            value={targetStatus}
            onChange={(e) => setTargetStatus(e.target.value as "ACTIVE" | "SUSPENDED" | "DEACTIVATED")}
            className="min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm"
          >
            <option value="ACTIVE">ACTIVE</option>
            <option value="SUSPENDED">SUSPENDED</option>
            <option value="DEACTIVATED">DEACTIVATED</option>
          </select>
          <input
            required
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="Required audit reason"
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3 text-sm"
          />
          <button type="submit" className="min-h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white">
            Apply status change
          </button>
        </form>

        <form onSubmit={handleAddPickupPoint} className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">Add field-verified pickup point</h2>
          <input
            required
            value={pointName}
            onChange={(e) => setPointName(e.target.value)}
            placeholder="Campus gate / public hub name"
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3 text-sm"
          />
          <div className="grid grid-cols-2 gap-2">
            <input
              value={pointLat}
              onChange={(e) => setPointLat(e.target.value)}
              placeholder="Latitude"
              className="min-h-10 rounded-lg border border-slate-300 px-3 text-xs"
            />
            <input
              value={pointLng}
              onChange={(e) => setPointLng(e.target.value)}
              placeholder="Longitude"
              className="min-h-10 rounded-lg border border-slate-300 px-3 text-xs"
            />
          </div>
          <input
            required
            value={pointSource}
            onChange={(e) => setPointSource(e.target.value)}
            placeholder="Verification source"
            className="min-h-10 w-full rounded-lg border border-slate-300 px-3 text-xs"
          />
          <input
            value={activeHours}
            onChange={(e) => setActiveHours(e.target.value)}
            placeholder="Active hours (e.g. 06:00-22:00)"
            className="min-h-10 w-full rounded-lg border border-slate-300 px-3 text-xs"
          />
          <input
            value={accessNotes}
            onChange={(e) => setAccessNotes(e.target.value)}
            placeholder="Access notes (pedestrian safety)"
            className="min-h-10 w-full rounded-lg border border-slate-300 px-3 text-xs"
          />
          <button type="submit" className="min-h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white">
            Save verified pickup point
          </button>
        </form>
      </div>
    </div>
  );
}
