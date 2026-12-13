"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import { fetchMyOffers, fetchMyRequests } from "@/lib/api/client";
import type { RideOffer, RideRequest } from "@/types/api";
import { BackendStatusBanner } from "./BackendStatusBanner";

export function DashboardView() {
  const { ready, token } = useAuthToken();
  const [offers, setOffers] = useState<RideOffer[]>([]);
  const [requests, setRequests] = useState<RideRequest[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) {
      return;
    }
    Promise.all([fetchMyOffers(token), fetchMyRequests(token)])
      .then(([offerList, reqList]) => {
        setOffers(offerList);
        setRequests(reqList);
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : "Could not load your rides.");
      });
  }, [token]);

  return (
    <div className="space-y-6">
      <BackendStatusBanner />

      <div className="grid grid-cols-2 gap-3">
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
      </div>

      {!ready ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">
          Checking sign-in session...
        </div>
      ) : !token ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
          <p>Sign in with your university email to publish ride offers or request seats.</p>
          <Link href="/sign-in" className="mt-2 inline-block font-semibold text-sky-700 hover:underline">
            Student sign-in
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {error ? (
            <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-900">
              {error}
            </p>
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
                      {r.seatsNeeded} seat{r.seatsNeeded === 1 ? "" : "s"} · {r.status}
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
                  <li key={o.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm">
                    <p className="font-semibold text-slate-900">
                      {o.originLabel} → {o.destinationLabel}
                    </p>
                    <p className="mt-1 text-xs text-slate-600">
                      {o.seatsAvailable}/{o.seatsTotal} seats available · {o.status}
                    </p>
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
