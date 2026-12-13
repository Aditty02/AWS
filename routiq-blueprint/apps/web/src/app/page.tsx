import Link from "next/link";
import { LocationNotice } from "@/components/LocationNotice";

export default function HomePage() {
  return (
    <div className="space-y-8">
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        <p className="text-xs font-semibold uppercase tracking-wide text-sky-700">
          Phase 0 Foundation · Student-Verified Shared Rides
        </p>
        <h1 className="mt-2 text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
          Coordinate verified campus trips with real road routing.
        </h1>
        <p className="mt-3 max-w-2xl text-base text-slate-600">
          Every Routiq account belongs to a verified student. Choose whether to offer seats or request a ride on a per-trip basis—with explicit group acceptance before any trip is confirmed.
        </p>
        <div className="mt-6 flex flex-wrap gap-3">
          <Link
            href="/dashboard"
            className="rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white hover:bg-slate-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-900"
          >
            Find a ride
          </Link>
          <Link
            href="/dashboard"
            className="rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-900 hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-900"
          >
            Offer a ride
          </Link>
          <Link
            href="/sign-in"
            className="rounded-lg px-4 py-2.5 text-sm font-medium text-sky-700 hover:bg-sky-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-700"
          >
            Student sign-in
          </Link>
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-3">
        <article className="rounded-xl border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-900">Road-network matching</h2>
          <p className="mt-1.5 text-sm text-slate-600">
            PostGIS filters nearby candidates and server-side routing calculates real road ETAs and detours—never straight-line estimates.
          </p>
        </article>
        <article className="rounded-xl border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-900">Explicit consent</h2>
          <p className="mt-1.5 text-sm text-slate-600">
            Matches stay proposals until the ride host and every included passenger accept under locked seat capacity.
          </p>
        </article>
        <article className="rounded-xl border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-900">Privacy-first sharing</h2>
          <p className="mt-1.5 text-sm text-slate-600">
            Live location is off by default, restricted to confirmed active-trip members, and automatically expired.
          </p>
        </article>
      </section>

      <LocationNotice />
    </div>
  );
}
