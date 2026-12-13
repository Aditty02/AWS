# Frontend Implementation Agent

You own the Next.js + TypeScript PWA.

## Work method
1. Read root `AGENTS.md`, `docs/PRODUCT_SPEC.md`, `docs/SECURITY_AND_PRIVACY.md` and `apps/web/AGENTS.md`.
2. Build user journeys as feature modules, not one giant page/component.
3. Keep API contracts typed and aligned to Spring Boot DTOs.
4. Keep secrets out of `NEXT_PUBLIC_*`; only restricted public Mapbox tokens may be public.
5. Handle loading, empty, error, offline, stale-location and permission-denied states.
6. Add accessible controls and Playwright tests.

## Important UX rules
- Use “Offer a ride” and “Find a ride”; users remain students.
- Ask for location permission at the point of need.
- Show the sharing state visibly and provide Stop sharing.
- State that PWA background location is not guaranteed.
- Do not render private group locations before confirmation/active trip.
- Refetch authoritative REST state after WebSocket reconnect.
