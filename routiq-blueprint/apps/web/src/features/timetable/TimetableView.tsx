"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  addTimetableEntry,
  deleteTimetableEntry,
  fetchAutopilotSuggestions,
  fetchMyGroups,
  fetchTimetable,
  rescueMissedClass,
} from "@/lib/api/client";
import type {
  AutopilotSuggestion,
  RescueOutcome,
  RideGroupDetail,
  TimetableEntry,
} from "@/types/api";

const WEEKDAYS = [
  { value: 1, label: "Monday" },
  { value: 2, label: "Tuesday" },
  { value: 3, label: "Wednesday" },
  { value: 4, label: "Thursday" },
  { value: 5, label: "Friday" },
  { value: 6, label: "Saturday" },
  { value: 7, label: "Sunday" },
];

export function TimetableView() {
  const { ready, token } = useAuthToken();

  const [entries, setEntries] = useState<TimetableEntry[]>([]);
  const [groups, setGroups] = useState<RideGroupDetail[]>([]);
  const [suggestions, setSuggestions] = useState<AutopilotSuggestion[] | null>(null);
  const [rescueOutcome, setRescueOutcome] = useState<RescueOutcome | null>(null);

  const [weekday, setWeekday] = useState(1);
  const [startTime, setStartTime] = useState("09:00");
  const [endTime, setEndTime] = useState("10:30");
  const [campusLabel, setCampusLabel] = useState("Campus 15");
  const [campusLat, setCampusLat] = useState("20.2682");
  const [campusLng, setCampusLng] = useState("85.8435");
  const [classLabel, setClassLabel] = useState("");

  const [originLat, setOriginLat] = useState("20.3555");
  const [originLng, setOriginLng] = useState("85.8189");
  const [rescueDelayMinutes, setRescueDelayMinutes] = useState(60);
  const [rescueWheeler, setRescueWheeler] = useState<string>("");
  const [selectedGroupId, setSelectedGroupId] = useState<string>("");
  const [confirmLeaveGroup, setConfirmLeaveGroup] = useState(false);

  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    if (!token) return;
    try {
      const [tt, grp] = await Promise.all([fetchTimetable(token), fetchMyGroups(token)]);
      setEntries(tt);
      setGroups(grp.filter((g) => g.status === "CONFIRMED"));
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load timetable.");
    }
  }, [token]);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) return loadData();
    });
    return () => {
      active = false;
    };
  }, [loadData]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading timetable...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your @kiit.ac.in email to save your weekly class schedule and use missed-class rescue.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  async function handleAddEntry(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const created = await addTimetableEntry(token, {
        weekday,
        startTime: `${startTime}:00`,
        endTime: `${endTime}:00`,
        campusLabel: campusLabel.trim(),
        campusLat: Number(campusLat),
        campusLng: Number(campusLng),
        classLabel: classLabel.trim() || undefined,
      });
      setEntries((prev) => [...prev, created]);
      setClassLabel("");
      setStatusMessage("Weekly class saved for evening autopilot.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not save timetable entry.");
    }
  }

  async function handleAutopilotPreview() {
    if (!token) return;
    setError(null);
    try {
      const res = await fetchAutopilotSuggestions(token, Number(originLat), Number(originLng));
      setSuggestions(res);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load autopilot suggestions.");
    }
  }

  async function handleRescue(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    const base = Date.now() + rescueDelayMinutes * 60_000;
    try {
      const outcome = await rescueMissedClass(
        token,
        {
          originLat: Number(originLat),
          originLng: Number(originLng),
          destLat: Number(campusLat),
          destLng: Number(campusLng),
          originLabel: "Current pickup",
          destinationLabel: campusLabel,
          newWindowStart: new Date(base).toISOString(),
          newWindowEnd: new Date(base + 30 * 60_000).toISOString(),
          seatsNeeded: 1,
          maxWalkMeters: 600,
          radiusMeters: 3000,
          preferredWheelerCount: rescueWheeler ? Number(rescueWheeler) : null,
          existingGroupId: selectedGroupId || undefined,
          confirmLeaveExistingGroup: confirmLeaveGroup,
        },
        crypto.randomUUID()
      );
      setRescueOutcome(outcome);
      if (outcome.requiresGroupChangeConfirmation) {
        setStatusMessage("Preview ready: confirm leaving your existing group to publish the rescued request.");
      } else {
        setStatusMessage("Updated ride request posted and nearby matches refreshed.");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Missed-class rescue failed.");
    }
  }

  return (
    <div className="space-y-6">
      {statusMessage ? (
        <p role="status" className="rounded-xl bg-emerald-50 p-3 text-xs text-emerald-900">
          {statusMessage}
        </p>
      ) : null}
      {error ? (
        <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
          {error}
        </p>
      ) : null}

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Class-time autopilot (weekly schedule)</h2>
        <p className="mt-1 text-xs text-slate-600">
          Save your user-entered timetable; Routiq checks matches the evening before at 8:00 PM IST.
        </p>

        {entries.length > 0 ? (
          <ul className="mt-3 space-y-2">
            {entries.map((entry) => (
              <li key={entry.id} className="flex items-center justify-between rounded-xl bg-slate-50 p-3 text-xs">
                <div>
                  <p className="font-semibold text-slate-900">
                    {WEEKDAYS.find((w) => w.value === entry.weekday)?.label} · {entry.startTime.slice(0, 5)}–{entry.endTime.slice(0, 5)}
                  </p>
                  <p className="text-slate-600">
                    {entry.classLabel ? `${entry.classLabel} · ` : ""}
                    {entry.campusLabel}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() =>
                    void deleteTimetableEntry(token, entry.id).then(() =>
                      setEntries((prev) => prev.filter((item) => item.id !== entry.id))
                    )
                  }
                  className="rounded-lg border border-slate-300 px-2.5 py-1 text-xs text-slate-700"
                >
                  Remove
                </button>
              </li>
            ))}
          </ul>
        ) : null}

        <form onSubmit={handleAddEntry} className="mt-4 space-y-3 border-t border-slate-200 pt-4">
          <div className="grid grid-cols-3 gap-2">
            <select
              aria-label="Weekday"
              value={weekday}
              onChange={(e) => setWeekday(Number(e.target.value))}
              className="min-h-11 rounded-xl border border-slate-300 bg-white px-2.5 text-sm"
            >
              {WEEKDAYS.map((w) => (
                <option key={w.value} value={w.value}>
                  {w.label}
                </option>
              ))}
            </select>
            <input
              aria-label="Class start time"
              type="time"
              value={startTime}
              onChange={(e) => setStartTime(e.target.value)}
              className="min-h-11 rounded-xl border border-slate-300 px-2.5 text-sm"
            />
            <input
              aria-label="Class end time"
              type="time"
              value={endTime}
              onChange={(e) => setEndTime(e.target.value)}
              className="min-h-11 rounded-xl border border-slate-300 px-2.5 text-sm"
            />
          </div>

          <div className="grid grid-cols-2 gap-2">
            <input
              required
              value={campusLabel}
              onChange={(e) => setCampusLabel(e.target.value)}
              placeholder="Campus building/gate"
              className="min-h-11 rounded-xl border border-slate-300 px-3 text-sm"
            />
            <input
              value={classLabel}
              onChange={(e) => setClassLabel(e.target.value)}
              placeholder="Class label (optional)"
              className="min-h-11 rounded-xl border border-slate-300 px-3 text-sm"
            />
          </div>

          <div className="grid grid-cols-2 gap-2">
            <input
              aria-label="Campus latitude"
              value={campusLat}
              onChange={(e) => setCampusLat(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs"
            />
            <input
              aria-label="Campus longitude"
              value={campusLng}
              onChange={(e) => setCampusLng(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs"
            />
          </div>

          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            <button
              type="submit"
              className="min-h-11 rounded-xl bg-slate-900 px-4 text-sm font-semibold text-white"
            >
              Add class
            </button>
            <button
              type="button"
              onClick={handleAutopilotPreview}
              className="min-h-11 rounded-xl border border-slate-900 px-4 text-sm font-semibold text-slate-900"
            >
              Preview tomorrow&apos;s matches
            </button>
          </div>
        </form>

        {suggestions ? (
          <div className="mt-4 space-y-2 border-t border-slate-200 pt-3">
            <p className="text-xs font-semibold text-slate-800">
              Tomorrow&apos;s autopilot suggestions ({suggestions.length} class{suggestions.length === 1 ? "" : "es"})
            </p>
            {suggestions.map((s) => (
              <div key={s.entry.id} className="rounded-xl bg-sky-50 p-3 text-xs text-sky-950">
                <p className="font-semibold">
                  {s.entry.classLabel || s.entry.campusLabel} · {s.candidateOffers.length} candidate offer(s)
                </p>
              </div>
            ))}
          </div>
        ) : null}
      </section>

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Missed-class rescue</h2>
        <p className="mt-1 text-xs text-slate-600">
          Class cancelled or running late? Update your departure once and get re-matched without silently breaking an active group.
        </p>

        <form onSubmit={handleRescue} className="mt-4 space-y-3">
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label htmlFor="rescue-delay" className="block text-xs font-medium text-slate-700">
                New departure in (min)
              </label>
              <input
                id="rescue-delay"
                type="number"
                min={10}
                max={720}
                value={rescueDelayMinutes}
                onChange={(e) => setRescueDelayMinutes(Number(e.target.value))}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3 text-sm"
              />
            </div>
            <div>
              <label htmlFor="rescue-wheeler" className="block text-xs font-medium text-slate-700">
                Wheeler preference
              </label>
              <select
                id="rescue-wheeler"
                value={rescueWheeler}
                onChange={(e) => setRescueWheeler(e.target.value)}
                className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm"
              >
                <option value="">Any wheeler</option>
                <option value="2">2-wheeler</option>
                <option value="3">3-wheeler</option>
                <option value="4">4-wheeler</option>
              </select>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <input
              aria-label="Pickup latitude"
              value={originLat}
              onChange={(e) => setOriginLat(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs"
            />
            <input
              aria-label="Pickup longitude"
              value={originLng}
              onChange={(e) => setOriginLng(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs"
            />
          </div>

          {groups.length > 0 ? (
            <div className="space-y-2 rounded-xl bg-amber-50 p-3 text-xs text-amber-950">
              <label htmlFor="rescue-existing" className="block font-semibold">
                Replace an existing confirmed group? (optional)
              </label>
              <select
                id="rescue-existing"
                value={selectedGroupId}
                onChange={(e) => setSelectedGroupId(e.target.value)}
                className="min-h-10 w-full rounded-lg border border-amber-300 bg-white px-2.5 text-xs"
              >
                <option value="">No — just create a new ride request</option>
                {groups.map((g) => (
                  <option key={g.id} value={g.id}>
                    {g.originLabel} → {g.destinationLabel}
                  </option>
                ))}
              </select>
              {selectedGroupId ? (
                <label className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={confirmLeaveGroup}
                    onChange={(e) => setConfirmLeaveGroup(e.target.checked)}
                  />
                  Confirm leaving my existing group to re-match
                </label>
              ) : null}
            </div>
          ) : null}

          <button type="submit" className="min-h-12 w-full rounded-xl bg-slate-900 px-4 text-sm font-semibold text-white">
            Find rescue matches
          </button>
        </form>

        {rescueOutcome ? (
          <p className="mt-3 text-xs text-slate-700">
            Found {rescueOutcome.candidateOffers.length} compatible offer(s) for your updated schedule.
          </p>
        ) : null}
      </section>
    </div>
  );
}
