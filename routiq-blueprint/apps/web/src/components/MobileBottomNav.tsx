"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const NAV_ITEMS = [
  { href: "/dashboard", label: "Home" },
  { href: "/rides/find", label: "Find" },
  { href: "/rides/offer", label: "Offer" },
  { href: "/timetable", label: "Classes" },
  { href: "/profile", label: "Profile" },
];

/**
 * Mobile-first bottom thumb-zone navigation (44px+ touch targets).
 */
export function MobileBottomNav() {
  const pathname = usePathname();

  return (
    <nav
      aria-label="Mobile navigation"
      className="fixed inset-x-0 bottom-0 z-40 border-t border-slate-200 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur sm:hidden"
    >
      <ul className="grid grid-cols-5">
        {NAV_ITEMS.map((item) => {
          const active = pathname === item.href || pathname.startsWith(`${item.href}/`);
          return (
            <li key={item.href}>
              <Link
                href={item.href}
                className={`flex min-h-12 items-center justify-center px-1 text-xs font-semibold ${
                  active ? "text-sky-700" : "text-slate-600 hover:text-slate-950"
                }`}
              >
                {item.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
