"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const NAV_ITEMS = [
  { href: "/dashboard", label: "Home", icon: "H" },
  { href: "/rides/find", label: "Find", icon: "F" },
  { href: "/rides/offer", label: "Offer", icon: "+" },
  { href: "/timetable", label: "Classes", icon: "C" },
  { href: "/profile", label: "Profile", icon: "P" },
];

/**
 * Mobile-first bottom thumb-zone navigation (44px+ touch targets).
 */
export function MobileBottomNav() {
  const pathname = usePathname();

  return (
    <nav
      aria-label="Mobile navigation"
      className="fixed inset-x-0 bottom-0 z-40 border-t border-slate-200/80 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur-md sm:hidden"
    >
      <ul className="grid grid-cols-5 px-1 py-1">
        {NAV_ITEMS.map((item) => {
          const active = pathname === item.href || pathname.startsWith(`${item.href}/`);
          return (
            <li key={item.href}>
              <Link
                href={item.href}
                className={`flex min-h-12 flex-col items-center justify-center rounded-xl px-1 text-[11px] font-semibold transition ${
                  active ? "bg-sky-50 text-sky-700" : "text-slate-600 hover:text-slate-950"
                }`}
              >
                <span
                  aria-hidden="true"
                  className={`mb-0.5 inline-flex h-5 w-5 items-center justify-center rounded-md text-[10px] font-bold ${
                    active ? "bg-sky-600 text-white" : "bg-slate-100 text-slate-700"
                  }`}
                >
                  {item.icon}
                </span>
                {item.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
