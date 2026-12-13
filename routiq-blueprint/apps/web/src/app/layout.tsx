import type { Metadata } from "next";
import type { ReactNode } from "react";
import { AppHeader } from "@/components/AppHeader";
import { MobileBottomNav } from "@/components/MobileBottomNav";
import "./globals.css";

export const metadata: Metadata = {
  title: "Routiq — KIIT Student Shared-Ride Platform",
  description:
    "Mobile-first student-verified shared rides with road-network routing, explicit group confirmation, and privacy-first trip safety.",
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="en">
      <body className="min-h-screen antialiased">
        <AppHeader />
        <main className="mx-auto max-w-5xl px-4 pb-24 pt-6 sm:px-6 sm:pb-10 sm:pt-8">{children}</main>
        <MobileBottomNav />
      </body>
    </html>
  );
}
