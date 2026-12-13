"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  fetchCampusGreenScore,
  fetchDemandHeatmap,
  fetchMyGreenScore,
  fetchMyGroups,
  fetchMyOffers,
  fetchMyProposals,
  fetchMyRequests,
  searchOfferMatches,
} from "@/lib/api/client";
import type {
  DemandHeatmapResponse,
  GreenScoreEstimate,
  MatchProposal,
  RideGroupDetail,
  RideOffer,
  RideRequest,
} from "@/types/api";
import { BackendStatusBanner } from "./BackendStatusBanner";

export function DashboardView() {
  const { ready, token } = useAuthToken();
  const [offers, setOffers] = useState<RideOffer[]>([]);
  const [requests, setRequests] = useState<RideRequest[]>([]);
  const [proposals, setProposals] = useState<MatchProposal[]>([]);
  const [groups, setGroups] = useState<RideGroupDetail[]>([]);
  const [myGreenScore, setMyGreenScore] = useState<GreenScoreEstimate | null>(null);
  const [campusGreenScore, setCampusGreenScore] = useState<GreenScoreEstimate | null>(null);
  const [heatmap, setHeatmap] = useState<DemandHeatmapResponse | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback(async () => {
    if (!token) return;
    try {
      const [offerList, reqList, propList, groupList, myGreen, campusGreen, hm] = await Promise.all([
        fetchMyOffers(token),
        fetchMyRequests(token),
        fetchMyProposals(token),
        fetchMyGroups(token),
        fetchMyGreenScore(token).catch(() => null),
        fetchCampusGreenScore(token).catch(() => null),
        fetchDemandHeatmap(token).catch(() => null),
      ]);
      setOffers(offerList);
      setRequests(reqList);
      setProposals(propList);
      setGroups(groupList);
      setMyGreenScore(myGreen);
      setCampusGreenScore(campusGreen);
      setHeatmap(hm);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load your rides.");
    }
  }, [token]);

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) return loadDashboard();
    });
    return () => {
      active = false;
    };
  }, [loadDashboard]);

  async function handleMatchSearch(offerId: string) {
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    try {
      const found = await searchOfferMatches(token, offerId, 3000);
      setStatusMessage(
        found.length > 0
          ? `Created/updated ${found.length} match proposal(s).`
          : "No compatible active requests found nearby yet."
      );
      await loadDashboard();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Match search failed.");
    }
  }

  return (
    <div className="space-y-6">
      <BackendStatusBanner />

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
        <Link
          href="/rides/find"
          className="flex min-h-12 items-center justify-center rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white hover:bg-slate-800"
        >
          Find a ride
        </Link>
        <Link
          href="/rides/offer"
          className="flex min-h-12 items-center justify-center rounded-xl border border-slate-300 bg-white px-4 py-3 text-sm font-semibold text-slate-900 hover:bg-slate-50"
        >
          Offer a ride
        </Link>
        <Link
          href="/timetable"
          className="col-span-2 flex min-h-12 items-center justify-center rounded-xl border border-sky-300 bg-sky-50 px-4 py-3 text-sm font-semibold text-sky-900 hover:bg-sky-100 sm:col-span-1"
        >
          Timetable & rescue
        </Link>
      </div>

      {!ready ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">
          Checking sign-in session...
        </div>
      ) : !token ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
          <p>Sign in with your @kiit.ac.in email to publish ride offers, review matches, or join active trips.</p>
          <Link href="/sign-in" className="mt-2 inline-block font-semibold text-sky-700 hover:underline">
            Student sign-in
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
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

          {myGreenScore ? (
            <section className="rounded-2xl border border-emerald-200 bg-emerald-50 p-4">
              <div className="flex items-center justify-between">
                <h2 className="text-sm font-semibold text-emerald-950">Green score (estimate)</h2>
                <span className="rounded-full bg-emerald-200 px-2 py-0.5 text-[11px] font-medium text-emerald-950">
                  {myGreenScore.completedSharedTrips} shared trip(s)
                </span>
              </div>
              <p className="mt-1 text-sm text-emerald-900">
                You: ~{myGreenScore.sharedKilometersEstimate} shared km · ~{myGreenScore.estimatedFuelSavedLiters} L fuel saved
                {campusGreenScore
                  ? ` | Campus total: ~${campusGreenScore.sharedKilometersEstimate} km (~${campusGreenScore.estimatedFuelSavedLiters} L)`
                  : ""}
              </p>
              <p className="mt-1 text-[11px] text-emerald-800">{myGreenScore.methodologyNote}</p>
            </section>
          ) : null}

          {heatmap ? (
            <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-semibold text-slate-900">Demand heatmap</h2>
                <span className="text-xs text-slate-500">Min {heatmap.minBucketThreshold} requests/cell</span>
              </div>
              {heatmap.buckets.length === 0 ? (
                <p className="mt-2 text-xs text-slate-600">
                  No coarse cells currently meet the privacy threshold ({heatmap.minBucketThreshold}+ active requests).
                </p>
              ) : (
                <ul className="mt-3 space-y-2">
                  {heatmap.buckets.map((b, idx) => (
                    <li key={`${b.cellLat}-${b.cellLng}-${idx}`} className="flex items-center justify-between rounded-xl bg-slate-50 p-3 text-xs">
                      <span className="font-medium text-slate-900">
                        Area ({b.cellLat.toFixed(2)}, {b.cellLng.toFixed(2)}) · {new Date(b.hourBucket).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
                      </span>
                      <span className="rounded-full bg-sky-100 px-2.5 py-0.5 font-semibold text-sky-900">
                        {b.requestCount} riders waiting
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          ) : null}

          {groups.length > 0 ? (
            <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <h2 className="text-base font-semibold text-slate-900">Your ride groups & active trips</h2>
              <ul className="mt-3 space-y-2">
                {groups.map((g) => (
                  <li key={g.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                    <div className="flex items-center justify-between gap-2">
                      <p className="font-semibold text-slate-900">
                        {g.originLabel} → {g.destinationLabel}
                      </p>
                      <span className="rounded-full bg-slate-200 px-2 py-0.5 text-xs font-medium text-slate-800">
                        {g.status}
                      </span>
                    </div>
                    <div className="mt-2 flex gap-3 text-xs font-semibold text-sky-700">
                      <Link href={`/groups/${g.id}`} className="hover:underline">
                        Group details
                      </Link>
                      {g.status === "IN_PROGRESS" || g.status === "COMPLETED" ? (
                        <Link href={`/trips/${g.id}`} className="hover:underline">
                          Active trip & safety
                        </Link>
                      ) : null}
                    </div>
                  </li>
                ))}
              </ul>
            </section>
          ) : null}

          {proposals.length > 0 ? (
            <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <h2 className="text-base font-semibold text-slate-900">Match proposals</h2>
              <ul className="mt-3 space-y-2">
                {proposals.map((p) => (
                  <li key={p.id} className="flex items-center justify-between rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                    <div>
                      <p className="font-semibold text-slate-900">
                        {p.originLabel} → {p.destinationLabel}
                      </p>
                      <p className="text-xs text-slate-600">
                        Score {Math.round(p.score)}/100 · {p.status}
                        {p.estimatedCostCapInr ? ` · Max share ₹${p.estimatedCostCapInr}` : ""}
                      </p>
                    </div>
                    <Link href={`/matches/${p.id}`} className="text-xs font-semibold text-sky-700 hover:underline">
                      Review
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          ) : null}

          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">Your ride requests</h2>
            {requests.length === 0 ? (
              <p className="mt-2 text-sm text-slate-600">No ride requests yet.</p>
            ) : (
              <ul className="mt-3 space-y-2">
                {requests.map((r) => (
                  <li key={r.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                    <p className="font-semibold text-slate-900">
                      {r.originLabel} → {r.destinationLabel}
                    </p>
                    <p className="mt-1 text-xs text-slate-600">
                      {r.seatsNeeded} seat{r.seatsNeeded === 1 ? "" : "s"}
                      {r.preferredWheelerCount ? ` · ${r.preferredWheelerCount}-wheeler` : " · Any wheeler"} · {r.status}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">Your offered rides</h2>
            {offers.length === 0 ? (
              <p className="mt-2 text-sm text-slate-600">No offered rides yet.</p>
            ) : (
              <ul className="mt-3 space-y-2">
                {offers.map((o) => (
                  <li key={o.id} className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                    <div>
                      <p className="font-semibold text-slate-900">
                        {o.originLabel} → {o.destinationLabel}
                      </p>
                      <p className="mt-1 text-xs text-slate-600">
                        {o.wheelerCount}-wheeler · {o.seatsAvailable}/{o.seatsTotal} seats available · {o.status}
                      </p>
                    </div>
                    {o.seatsAvailable > 0 && (o.status === "PUBLISHED" || o.status === "CONFIRMED") ? (
                      <button
                        type="button"
                        onClick={() => void handleMatchSearch(o.id)}
                        className="min-h-10 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white"
                      >
                        Find matches
                      </button>
                    ) : null}
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
