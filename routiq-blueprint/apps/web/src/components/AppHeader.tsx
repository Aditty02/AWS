import Link from "next/link";

export function AppHeader() {
  return (
    <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur">
      <nav
        aria-label="Primary navigation"
        className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3 sm:px-6"
      >
        <Link
          href="/"
          className="text-lg font-bold tracking-tight text-slate-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-900"
        >
          Routiq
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
          <Link href="/sign-in" className="text-sky-700 hover:text-sky-900">
            Sign in
          </Link>
        </div>
        <Link
          href="/sign-in"
          className="rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-medium text-white sm:hidden"
        >
          Sign in
        </Link>
      </nav>
    </header>
  );
}
