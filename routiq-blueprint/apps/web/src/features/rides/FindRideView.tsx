"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuthToken } from "@/hooks/useAuthToken";
import {
  createRideRequest,
  fetchMeetHalfway,
  fetchMyPreferences,
  fetchPickupPointsNear,
  fetchRouteEstimate,
  findNearbyOffers,
} from "@/lib/api/client";
import type {
  MeetHalfwayCandidate,
  NearbyOfferCandidate,
  PickupPoint,
  RouteEstimate,
} from "@/types/api";

export function FindRideView() {
  const { ready, token } = useAuthToken();

  const [originLabel, setOriginLabel] = useState("Campus North Gate");
  const [originLat, setOriginLat] = useState("20.3555");
  const [originLng, setOriginLng] = useState("85.8189");
  const [destLabel, setDestLabel] = useState("Transit Hub");
  const [destLat, setDestLat] = useState("20.2682");
  const [destLng, setDestLng] = useState("85.8435");
  const [seatsNeeded, setSeatsNeeded] = useState(1);
  const [preferredWheeler, setPreferredWheeler] = useState<string>("");

  const [pickupPoints, setPickupPoints] = useState<PickupPoint[]>([]);
  const [halfwayPoints, setHalfwayPoints] = useState<MeetHalfwayCandidate[]>([]);
  const [candidates, setCandidates] = useState<NearbyOfferCandidate[] | null>(null);
  const [routeEstimate, setRouteEstimate] = useState<RouteEstimate | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    fetchMyPreferences(token)
      .then((pref) => {
        if (pref.preferredWheelerCount) {
          setPreferredWheeler(String(pref.preferredWheelerCount));
        }
      })
      .catch(() => undefined);
  }, [token]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your @kiit.ac.in email to search nearby rides and submit a request.</p>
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

  function useCurrentGpsForOrigin() {
    if (!("geolocation" in navigator)) {
      setError("Browser geolocation is not supported on this device.");
      return;
    }
    setError(null);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setOriginLat(pos.coords.latitude.toFixed(6));
        setOriginLng(pos.coords.longitude.toFixed(6));
        setOriginLabel("Current GPS location");
        setStatusMessage(`Updated pickup coordinates (±${Math.round(pos.coords.accuracy)}m).`);
      },
      (geoErr) => {
        setError(`Could not read current location: ${geoErr.message}`);
      },
      { enableHighAccuracy: true, maximumAge: 10000, timeout: 10000 }
    );
  }

  async function loadMeetHalfway(offer: NearbyOfferCandidate) {
    if (!token) return;
    setError(null);
    try {
      const points = await fetchMeetHalfway(token, {
        driverOriginLat: offer.offer.originLat,
        driverOriginLng: offer.offer.originLng,
        driverDestLat: offer.offer.destLat,
        driverDestLng: offer.offer.destLng,
        riderLat: Number(originLat),
        riderLng: Number(originLng),
        radiusMeters: 2500,
      });
      setHalfwayPoints(points);
      if (points.length === 0) {
        setStatusMessage("No approved meet-halfway points found within 2.5 km.");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Meet-halfway route calculation unavailable.");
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
        preferredWheelerCount: preferredWheeler ? Number(preferredWheeler) : null,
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
          preferredWheelerCount: preferredWheeler ? Number(preferredWheeler) : null,
        },
        crypto.randomUUID()
      );
      setStatusMessage(
        `Ride request published (${created.status}${created.preferredWheelerCount ? ` · ${created.preferredWheelerCount}-wheeler` : ""}).`
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not publish ride request.");
    }
  }

  return (
    <div className="space-y-5">
      <form onSubmit={searchOffers} className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="space-y-2">
          <div className="flex items-center justify-between gap-2">
            <label htmlFor="find-origin-label" className="text-sm font-medium text-slate-700">
              Pickup area
            </label>
            <div className="flex items-center gap-3">
              <button
                type="button"
                onClick={useCurrentGpsForOrigin}
                className="text-xs font-semibold text-emerald-700 hover:underline"
              >
                Use current GPS
              </button>
              <button
                type="button"
                onClick={loadNearbyPickupPoints}
                className="text-xs font-semibold text-sky-700 hover:underline"
              >
                Load nearby points
              </button>
            </div>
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

        <div className="grid grid-cols-2 gap-3">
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
          <div>
            <label htmlFor="find-wheeler" className="block text-sm font-medium text-slate-700">
              Vehicle wheeler
            </label>
            <select
              id="find-wheeler"
              value={preferredWheeler}
              onChange={(e) => setPreferredWheeler(e.target.value)}
              className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-base"
            >
              <option value="">Any (2 / 3 / 4)</option>
              <option value="2">2-wheeler</option>
              <option value="3">3-wheeler</option>
              <option value="4">4-wheeler</option>
            </select>
          </div>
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

      {halfwayPoints.length > 0 ? (
        <section className="space-y-2 rounded-2xl border border-sky-200 bg-sky-50 p-4">
          <h2 className="text-sm font-semibold text-sky-950">Meet-halfway approved pickup points</h2>
          <ul className="space-y-2">
            {halfwayPoints.map((hp) => (
              <li key={hp.pickupPoint.id} className="rounded-xl bg-white p-3 text-xs">
                <p className="font-semibold text-slate-900">
                  {hp.pickupPoint.name} ({hp.pickupPoint.verificationState})
                </p>
                <p className="mt-0.5 text-slate-600">
                  Walk: {hp.walkingDistanceMeters} m (~{Math.max(1, Math.round(hp.walkingDurationSeconds / 60))} min) ·
                  Host detour: ~{Math.round(hp.driverDetourSeconds / 60)} min
                </p>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      {candidates ? (
        <section className="space-y-3">
          <h2 className="text-base font-semibold text-slate-900">Nearby candidate offers ({candidates.length})</h2>
          {candidates.length === 0 ? (
            <p className="rounded-2xl border border-slate-200 bg-white p-4 text-sm text-slate-600">
              No matching offers in this radius, wheeler filter, and departure window yet. Post your ride request so drivers can match.
            </p>
          ) : (
            candidates.map((c) => (
              <article key={c.offer.id} className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
                <div className="flex items-center justify-between gap-2">
                  <p className="text-sm font-semibold text-slate-900">
                    {c.offer.driverDisplayName} · {c.offer.wheelerCount}-wheeler
                  </p>
                  <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-medium text-emerald-800">
                    {c.offer.seatsAvailable} seats left
                  </span>
                </div>
                <p className="mt-1 text-sm text-slate-700">
                  {c.offer.originLabel} → {c.offer.destinationLabel}
                </p>
                <div className="mt-2 flex flex-wrap items-center justify-between gap-2">
                  <p className="text-xs text-slate-500">
                    Proximity filter: {Math.round(c.originProximityMeters)} m origin ·{" "}
                    {Math.round(c.destinationProximityMeters)} m dest
                  </p>
                  <button
                    type="button"
                    onClick={() => void loadMeetHalfway(c)}
                    className="text-xs font-semibold text-sky-700 hover:underline"
                  >
                    Suggest meet-halfway point
                  </button>
                </div>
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
