import Link from "next/link";

export function AppHeader() {
  return (
    <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/90 backdrop-blur-md">
      <nav
        aria-label="Primary navigation"
        className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3 sm:px-6"
      >
        <Link
          href="/"
          className="flex items-center gap-2 text-lg font-bold tracking-tight text-slate-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-900"
        >
          <span className="clay-icon-well inline-flex h-8 w-8 items-center justify-center rounded-xl text-sm font-extrabold text-sky-700">
            R
          </span>
          <span>Routiq</span>
          <span className="hidden rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700 sm:inline-block">
            @kiit.ac.in
          </span>
        </Link>

        <div className="hidden items-center gap-5 text-sm font-medium text-slate-700 sm:flex">
          <Link href="/dashboard" className="hover:text-slate-950">
            Dashboard
          </Link>
          <Link href="/rides/find" className="hover:text-slate-950">
            Find a ride
          </Link>
          <Link href="/rides/offer" className="hover:text-slate-950">
            Offer a ride
          </Link>
          <Link href="/timetable" className="hover:text-slate-950">
            Timetable
          </Link>
          <Link href="/profile" className="hover:text-slate-950">
            Profile
          </Link>
          <Link
            href="/sign-in"
            className="clay-btn-primary rounded-xl px-3.5 py-1.5 text-xs font-semibold text-white"
          >
            Sign in
          </Link>
        </div>

        <Link
          href="/sign-in"
          className="clay-btn-primary rounded-xl px-3.5 py-1.5 text-xs font-semibold text-white sm:hidden"
        >
          Sign in
        </Link>
      </nav>
    </header>
  );
}
