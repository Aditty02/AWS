import Image from "next/image";
import Link from "next/link";
import { LocationNotice } from "@/components/LocationNotice";

const PILLARS = [
  {
    title: "Real Road Matching & Meet-Halfway",
    body: "PostGIS filters nearby riders, Mapbox auto-suggests campus spots, and Meet-halfway recommends safe gates a short walk away to cut detours.",
    image: "/images/clay-route-map.jpg",
    alt: "Claymorphic 3D route map with pickup pins",
  },
  {
    title: "Safe-Arrival, Deviation & SMS Pass",
    body: "Group-only live GPS when active, 3-sample route-change checks, post-trip 'Reached safely?' check-ins, and SMS trip passes for family.",
    image: "/images/clay-shield-safety.jpg",
    alt: "Claymorphic 3D safety shield icon",
  },
  {
    title: "Fare Lock & Campus Green Score",
    body: "See your maximum fare cap upfront before requesting—even if another rider drops out—and track shared km and estimated fuel saved.",
    image: "/images/clay-green-leaf.jpg",
    alt: "Claymorphic 3D green eco leaf and fare lock icon",
  },
];

const ALL_FEATURES = [
  { name: "Class-time autopilot", desc: "Save your weekly timetable and get ride matches suggested the night before at 20:00 IST." },
  { name: "Missed-class rescue", desc: "Class cancelled or running late? Update once and re-match with explicit group confirmation." },
  { name: "Meet-halfway pickup", desc: "Verified campus gates a short walk away when walking cuts driver detour and fare." },
  { name: "Safe-arrival check", desc: "Post-trip 'Reached safely?' prompt with automated SMS escalation if you don't reply." },
  { name: "Route-change alert", desc: "Debounced 3-sample corridor check warns riders if the vehicle leaves the planned road route." },
  { name: "Demand heatmap", desc: "Shows high-demand corridors (>= 5 requests privacy filter) so drivers know when to offer seats." },
  { name: "Fare lock", desc: "Maximum cost-sharing cap locked upfront at match time—never rises if a co-rider drops." },
  { name: "No-smartphone trip pass", desc: "Text driver, vehicle, gate, and fare details via SMS so family don't need the app." },
  { name: "Green score & 2/3/4W", desc: "Choose 2-wheeler, 3-wheeler, or 4-wheeler rides and track estimated fuel saved." },
];

export default function HomePage() {
  return (
    <div className="space-y-8 pb-6">
      <section className="clay-card overflow-hidden rounded-3xl p-6 sm:p-8">
        <div className="grid items-center gap-6 lg:grid-cols-12">
          <div className="space-y-4 lg:col-span-7">
            <div className="inline-flex flex-wrap items-center gap-2 rounded-full border border-sky-200 bg-sky-50 px-3 py-1 text-xs font-semibold text-sky-800">
              <span>KIIT Student Rides</span>
              <span className="text-sky-400">·</span>
              <span>@kiit.ac.in Verified Only</span>
            </div>

            <h1 className="text-3xl font-extrabold tracking-tight text-slate-900 sm:text-4xl">
              Verified campus rides on real roads, built for student safety.
            </h1>

            <p className="max-w-xl text-sm leading-relaxed text-slate-600 sm:text-base">
              Share 2-wheeler, 3-wheeler, or 4-wheeler commutes between KIIT campuses, hostels, Patia, and the station.
              Every match requires explicit host & rider consent with locked fare caps.
            </p>

            <div className="flex flex-wrap gap-3 pt-1">
              <Link
                href="/rides/find"
                className="clay-btn-primary inline-flex min-h-12 items-center justify-center rounded-2xl px-5 py-3 text-sm font-semibold text-white"
              >
                Find a ride
              </Link>
              <Link
                href="/rides/offer"
                className="clay-card inline-flex min-h-12 items-center justify-center rounded-2xl px-5 py-3 text-sm font-semibold text-slate-900 hover:bg-slate-50"
              >
                Offer a ride
              </Link>
              <Link
                href="/sign-in"
                className="inline-flex min-h-12 items-center justify-center rounded-2xl px-4 py-3 text-sm font-semibold text-sky-700 hover:bg-sky-50"
              >
                Sign in with @kiit.ac.in →
              </Link>
            </div>
          </div>

          <div className="lg:col-span-5">
            <div className="clay-inset relative overflow-hidden rounded-3xl p-2">
              <Image
                src="/images/hero-campus-ride.jpg"
                alt="Claymorphic illustration of KIIT students sharing a campus ride"
                width={720}
                height={540}
                priority
                className="h-auto w-full rounded-2xl object-cover"
              />
            </div>
          </div>
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-3">
        {PILLARS.map((pillar) => (
          <article key={pillar.title} className="clay-card flex flex-col justify-between rounded-3xl p-5">
            <div>
              <div className="clay-icon-well mb-4 inline-flex h-16 w-16 items-center justify-center overflow-hidden rounded-2xl p-1.5">
                <Image
                  src={pillar.image}
                  alt={pillar.alt}
                  width={64}
                  height={64}
                  className="h-full w-full rounded-xl object-cover"
                />
              </div>
              <h2 className="text-base font-bold text-slate-900">{pillar.title}</h2>
              <p className="mt-1.5 text-xs leading-relaxed text-slate-600 sm:text-sm">{pillar.body}</p>
            </div>
          </article>
        ))}
      </section>

      <section className="clay-card rounded-3xl p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-emerald-700">9 Student-First Features</p>
            <h2 className="text-xl font-bold text-slate-900">Everything built for daily KIIT commutes</h2>
          </div>
          <Link href="/dashboard" className="text-xs font-semibold text-sky-700 hover:underline">
            Open Dashboard →
          </Link>
        </div>

        <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {ALL_FEATURES.map((feat) => (
            <div key={feat.name} className="rounded-2xl border border-slate-200/80 bg-white/80 p-4 shadow-xs">
              <h3 className="text-sm font-bold text-slate-900">{feat.name}</h3>
              <p className="mt-1 text-xs leading-relaxed text-slate-600">{feat.desc}</p>
            </div>
          ))}
        </div>
      </section>

      <LocationNotice />
    </div>
  );
}
