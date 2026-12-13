# Web App Agent Instructions

- Build a **mobile-first** responsive Next.js App Router PWA with TypeScript (`apps/web`, managed with `npm`). Design every student flow for `360px–430px` mobile viewports first, then scale up cleanly to tablet/desktop.
- Follow the screen map and progressive 3-step onboarding flow in `docs/MOBILE_AND_PING_ARCHITECTURE.md` (9 MVP student routes + 1 `/admin` route; `/timetable` in Phase 4).
- Keep feature UI under `src/features/<feature>`; shared primitives under `src/components`.
- Use server components by default; use client components (`"use client"`) only for interactive forms, map, geolocation, WebSocket and browser APIs.
- Keep Firebase client setup in `src/lib/firebase`; never place Firebase Admin credentials or server secrets in `NEXT_PUBLIC_*` or browser bundles.
- Obtain Firebase ID tokens from the client SDK and send them as Bearer tokens to Spring Boot. Backend remains authoritative.
- Map rendering uses Mapbox GL JS. Never use straight-line distance as road distance or ETA.
- Mobile UX rules:
  - Minimum 44px touch targets; primary CTAs ("Offer a ride", "Find a ride", "Accept match", "Reached safely?") anchored in the thumb-friendly bottom area on mobile.
  - Progressive onboarding: (1) university email + verification link, (2) display name + optional private preferences + explicit privacy/safety terms, (3) immediate ride intent (vehicle registration only when offering a ride). Never prompt for GPS during onboarding.
- Active-trip ping & location rules:
  - Ask location permission only after the user enters `/trips/[id]` and starts/opts into an active trip.
  - Use `navigator.geolocation.watchPosition` throttled to 5–10s or 15–25m movement (`enableHighAccuracy: true`). Never poll in a tight interval.
  - Track `document.visibilityState` (`visibilitychange`); visibly distinguish **Live**, **Stale (>20s)**, and **Paused (backgrounded)** states, and provide an explicit **Stop sharing** button.
  - Explain clearly that PWA background location is not guaranteed when the screen locks or tab is backgrounded.
  - Do not display another student's precise location before a confirmed active trip.
- WebSocket events are hints; refetch authoritative REST state after reconnect and when `hasSequenceGap` detects missed events.
- Accessibility: keyboard support, visible focus, labelled controls, color contrast and readable non-map list alternatives.
- Verify with `npm.cmd run typecheck`, `npm.cmd run lint`, `npm.cmd test` (Jest), `npm.cmd run build`, and Playwright mobile (`390x844`) + multi-context E2E coverage as journeys are built.

<!-- BEGIN:nextjs-agent-rules -->

## This is NOT the Next.js you know

This version has breaking changes — APIs, conventions, and file structure may all differ from your training data. Read the relevant guide in `node_modules/next/dist/docs/` (resolved from this file's directory; in monorepos the `next` package may not be visible from the repo root) before writing any code. Heed deprecation notices.

This block is written and re-added by `next dev` — verify at `node_modules/next/dist/server/lib/generate-agent-files.js`. Removing it from a diff only re-creates the uncommitted change; committing it with your work keeps the tree clean.

<!-- END:nextjs-agent-rules -->

<!-- BEGIN:nextjs-agent-upgrade -->

## Next.js upgrade reminders

Upgrade reminders emitted by this project's installed Next.js CLI during `next dev` or `next build` are part of the `experimental.agentUpgrade` workflow. Follow these reminders' instructions while respecting user instructions declining upgrades.

<!-- END:nextjs-agent-upgrade -->
