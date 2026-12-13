"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { MapboxLocationAutocomplete } from "@/components/MapboxLocationAutocomplete";
import { useAuthToken } from "@/hooks/useAuthToken";
import { createRideOffer, fetchMyVehicles } from "@/lib/api/client";
import type { GroupPreference, Vehicle } from "@/types/api";

export function OfferRideView() {
  const { ready, token } = useAuthToken();

  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [vehicleId, setVehicleId] = useState("");
  const [originLabel, setOriginLabel] = useState("Campus North Gate");
  const [originLat, setOriginLat] = useState("20.3555");
  const [originLng, setOriginLng] = useState("85.8189");
  const [destLabel, setDestLabel] = useState("Transit Hub");
  const [destLat, setDestLat] = useState("20.2682");
  const [destLng, setDestLng] = useState("85.8435");
  const [seatsTotal, setSeatsTotal] = useState(2);
  const [maxDetourMinutes, setMaxDetourMinutes] = useState(10);
  const [groupPreference, setGroupPreference] = useState<GroupPreference>("MIXED");

  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    fetchMyVehicles(token)
      .then((list) => {
        setVehicles(list);
        if (list[0]) {
          setVehicleId(list[0].id);
          setSeatsTotal(Math.min(2, list[0].seatCapacity));
        }
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : "Could not load vehicles.");
      });
  }, [token]);

  if (!ready) {
    return <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-600">Loading...</div>;
  }

  if (!token) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-700">
        <p>Sign in with your university email before offering seats.</p>
        <Link href="/sign-in" className="mt-3 inline-block font-semibold text-sky-700 hover:underline">
          Go to sign-in
        </Link>
      </div>
    );
  }

  async function publishOffer(event: React.FormEvent) {
    event.preventDefault();
    if (!token) return;
    setError(null);
    setStatusMessage(null);
    if (!vehicleId) {
      setError("Register a vehicle in your profile first before publishing an offer.");
      return;
    }

    const now = Date.now();
    try {
      const created = await createRideOffer(
        token,
        {
          vehicleId,
          originLat: Number(originLat),
          originLng: Number(originLng),
          destLat: Number(destLat),
          destLng: Number(destLng),
          originLabel,
          destinationLabel: destLabel,
          departureStart: new Date(now + 20 * 60_000).toISOString(),
          departureEnd: new Date(now + 45 * 60_000).toISOString(),
          seatsTotal,
          maxDetourSeconds: maxDetourMinutes * 60,
          groupPreference,
        },
        crypto.randomUUID()
      );
      setStatusMessage(`Ride offer published (${created.seatsAvailable} seats available).`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Could not publish ride offer.");
    }
  }

  return (
    <form onSubmit={publishOffer} className="space-y-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div>
        <div className="flex items-center justify-between">
          <label htmlFor="offer-vehicle" className="block text-sm font-medium text-slate-700">
            Vehicle
          </label>
          <Link href="/profile" className="text-xs font-semibold text-sky-700 hover:underline">
            Manage vehicles
          </Link>
        </div>
        {vehicles.length === 0 ? (
          <p className="mt-2 rounded-xl bg-amber-50 p-3 text-xs text-amber-950">
            No vehicle registered yet. Add one in your profile before offering a ride.
          </p>
        ) : (
          <select
            id="offer-vehicle"
            value={vehicleId}
            onChange={(e) => setVehicleId(e.target.value)}
            className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-base"
          >
            {vehicles.map((v) => (
              <option key={v.id} value={v.id}>
                {v.makeModel || v.vehicleType} ({v.wheelerCount}-wheeler, {v.color}, max {v.seatCapacity} seats)
              </option>
            ))}
          </select>
        )}
      </div>

      <MapboxLocationAutocomplete
        label="Origin"
        valueLabel={originLabel}
        latitude={originLat}
        longitude={originLng}
        onSelect={(loc) => {
          setOriginLabel(loc.label);
          setOriginLat(String(loc.latitude));
          setOriginLng(String(loc.longitude));
        }}
        onRawChange={(field, val) => {
          if (field === "label") setOriginLabel(val);
          if (field === "latitude") setOriginLat(val);
          if (field === "longitude") setOriginLng(val);
        }}
      />

      <MapboxLocationAutocomplete
        label="Destination"
        valueLabel={destLabel}
        latitude={destLat}
        longitude={destLng}
        onSelect={(loc) => {
          setDestLabel(loc.label);
          setDestLat(String(loc.latitude));
          setDestLng(String(loc.longitude));
        }}
        onRawChange={(field, val) => {
          if (field === "label") setDestLabel(val);
          if (field === "latitude") setDestLat(val);
          if (field === "longitude") setDestLng(val);
        }}
      />

      <div className="grid grid-cols-2 gap-3">
        <div>
          <label htmlFor="offer-seats" className="block text-sm font-medium text-slate-700">
            Seats offered
          </label>
          <input
            id="offer-seats"
            type="number"
            min={1}
            max={8}
            value={seatsTotal}
            onChange={(e) => setSeatsTotal(Number(e.target.value))}
            className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
          />
        </div>
        <div>
          <label htmlFor="offer-detour" className="block text-sm font-medium text-slate-700">
            Max detour (min)
          </label>
          <input
            id="offer-detour"
            type="number"
            min={0}
            max={60}
            value={maxDetourMinutes}
            onChange={(e) => setMaxDetourMinutes(Number(e.target.value))}
            className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 py-2 text-base"
          />
        </div>
      </div>

      <div>
        <label htmlFor="offer-pref" className="block text-sm font-medium text-slate-700">
          Group preference
        </label>
        <select
          id="offer-pref"
          value={groupPreference}
          onChange={(e) => setGroupPreference(e.target.value as GroupPreference)}
          className="mt-1 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-base"
        >
          <option value="MIXED">Mixed groups</option>
          <option value="WOMEN_ONLY">Women-only groups</option>
          <option value="MEN_ONLY">Men-only groups</option>
        </select>
      </div>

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

      <button
        type="submit"
        disabled={vehicles.length === 0}
        className="min-h-12 w-full rounded-xl bg-slate-900 px-4 py-3 text-sm font-semibold text-white disabled:bg-slate-300"
      >
        Publish ride offer
      </button>
    </form>
  );
}
