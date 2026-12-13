"use client";

import Link from "next/link";
import { useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  createRideRequest,
  fetchPickupPointsNear,
  fetchRouteEstimate,
  findNearbyOffers,
} from "@/lib/api/client";
import type { NearbyOfferCandidate, PickupPoint, RouteEstimate } from "@/types/api";

export function FindRideView() {
  const { ready, token } = useAuthToken();

  const [originLabel, setOriginLabel] = useState("Campus North Gate");
  const [originLat, setOriginLat] = useState("20.3555");
  const [originLng, setOriginLng] = useState("85.8189");
  const [destLabel, setDestLabel] = useState("Transit Hub");
  const [destLat, setDestLat] = useState("20.2682");
  const [destLng, setDestLng] = useState("85.8435");
  const [seatsNeeded, setSeatsNeeded] = useState(1);

  const [pickupPoints, setPickupPoints] = useState<PickupPoint[]>([]);
  const [candidates, setCandidates] = useState<NearbyOfferCandidate[] | null>(null);
  const [routeEstimate, setRouteEstimate] = useState<RouteEstimate | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email to search nearby rides and submit a request.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  async function loadNearbyPickupPoints() {
    if (!token) return;
    setError(null);
    try {
      const points = await fetchPickupPointsNear(token, Number(originLat), Number(originLng), 5000);
      setPickupPoints(points);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not load pickup points.");
    }
  }

  async function searchOffers(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    const now = Date.now();
    const windowStart = new Date(now + 10 * 60_000).toISOString();
    const windowEnd = new Date(now + 120 * 60_000).toISOString();

    try {
      const results = await findNearbyOffers(token, {
        originLat: Number(originLat),
        originLng: Number(originLng),
        destLat: Number(destLat),
        destLng: Number(destLng),
        windowStart,
        windowEnd,
        radiusMeters: 3000,
        seatsNeeded,
      });
      setCandidates(results);

      try {
        const estimate = await fetchRouteEstimate(
          token,
          Number(originLat),
          Number(originLng),
          Number(destLat),
          Number(destLng)
        );
        setRouteEstimate(estimate);
      } catch {
        setRouteEstimate(null);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not search nearby offers.");
    }
  }

  async function submitRideRequest() {
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    const now = Date.now();
    try {
      const created = await createRideRequest(
        token,
        {
          originLat: Number(originLat),
          originLng: Number(originLng),
          destLat: Number(destLat),
          destLng: Number(destLng),
          originLabel,
          destinationLabel: destLabel,
          windowStart: new Date(now + 15 * 60_000).toISOString(),
          windowEnd: new Date(now + 60 * 60_000).toISOString(),
          seatsNeeded,
          maxWalkMeters: 500,
        },
        crypto.randomUUID()
      );
      setStatusMessage(`Ride request published (${created.status}).`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not publish ride request.");
    }
  }

  return (
    <div className="space-y-5">
      <form onSubmit={searchOffers} className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <label htmlFor="find-origin-label" className="text-sm font-medium text-slate-700">
              Pickup area
            </label>
            <button
              type="button"
              onClick={loadNearbyPickupPoints}
              className="text-xs font-semibold text-sky-700 hover:underline"
            >
              Load nearby points
            </button>
          </div>
          <input
            id="find-origin-label"
            value={originLabel}
            onChange={(e) => setOriginLabel(e.target.value)}
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
          />
          <div className="grid grid-cols-2 gap-2">
            <input
              aria-label="Origin latitude"
              value={originLat}
              onChange={(e) => setOriginLat(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs text-slate-700"
            />
            <input
              aria-label="Origin longitude"
              value={originLng}
              onChange={(e) => setOriginLng(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs text-slate-700"
            />
          </div>
        </div>

        {pickupPoints.length > 0 ? (
          <div className="space-y-1.5 rounded-xl bg-slate-50 p-3">
            <p className="text-xs font-semibold text-slate-700">Nearby pickup points</p>
            <div className="flex flex-wrap gap-2">
              {pickupPoints.map((pt) => (
                <button
                  key={pt.id}
                  type="button"
                  onClick={() => {
                    setOriginLabel(pt.name);
                    setOriginLat(String(pt.latitude));
                    setOriginLng(String(pt.longitude));
                  }}
                  className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-left text-xs text-slate-800"
                >
                  {pt.name} ({pt.verificationState})
                </button>
              ))}
            </div>
          </div>
        ) : null}

        <div className="space-y-2">
          <label htmlFor="find-dest-label" className="block text-sm font-medium text-slate-700">
            Destination
          </label>
          <input
            id="find-dest-label"
            value={destLabel}
            onChange={(e) => setDestLabel(e.target.value)}
            className="min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
          />
          <div className="grid grid-cols-2 gap-2">
            <input
              aria-label="Destination latitude"
              value={destLat}
              onChange={(e) => setDestLat(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs text-slate-700"
            />
            <input
              aria-label="Destination longitude"
              value={destLng}
              onChange={(e) => setDestLng(e.target.value)}
              className="min-h-10 rounded-lg border border-slate-200 px-3 text-xs text-slate-700"
            />
          </div>
        </div>

        <div>
          <label htmlFor="find-seats" className="block text-sm font-medium text-slate-700">
            Seats needed
          </label>
          <input
            id="find-seats"
            type="number"
            min={1}
            max={4}
            value={seatsNeeded}
            onChange={(e) => setSeatsNeeded(Number(e.target.value))}
            className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
          />
        </div>

        <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
          <button
            type="submit"
            className="min-h-12 rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white"
          >
            Search compatible offers
          </button>
          <button
            type="button"
            onClick={submitRideRequest}
            className="min-h-12 rounded-xl border border-slate-900 px-4 py-3 text-sm font-semibold text-slate-900"
          >
            Post ride request
          </button>
        </div>
      </form>

      {routeEstimate ? (
        <div className="rounded-xl border border-sky-200 bg-sky-50 p-4 text-xs text-sky-950">
          Road route estimate ({routeEstimate.provider}): {(routeEstimate.distanceMeters / 1000).toFixed(1)} km ·{" "}
          {Math.round(routeEstimate.durationSeconds / 60)} min
        </div>
      ) : null}

      {candidates ? (
        <section className="space-y-3">
          <h2 className="text-base font-semibold text-slate-900">Nearby candidate offers ({candidates.length})</h2>
          {candidates.length === 0 ? (
            <p className="rounded-2xl border border-slate-200 bg-white p-4 text-sm text-slate-600">
              No matching offers in this radius and departure window yet. Post your ride request so drivers can match.
            </p>
          ) : (
            candidates.map((c) => (
              <article key={c.offer.id} className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <div className="flex items-center justify-between">
                  <p className="text-sm font-semibold text-slate-900">{c.offer.driverDisplayName}</p>
                  <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-medium text-emerald-800">
                    {c.offer.seatsAvailable} seats left
                  </span>
                </div>
                <p className="mt-1 text-sm text-slate-700">
                  {c.offer.originLabel} → {c.offer.destinationLabel}
                </p>
                <p className="mt-1 text-xs text-slate-500">
                  Coarse proximity filter: {Math.round(c.originProximityMeters)} m from origin ·{" "}
                  {Math.round(c.destinationProximityMeters)} m from destination
                </p>
              </article>
            ))
          )}
        </section>
      ) : null}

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
    </div>
  );
}
