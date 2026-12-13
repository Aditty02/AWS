# ADR 0002: Phase 5 Mobile Strategy — PWA First, Native Wrapper Trigger Criteria

- **Status:** Accepted
- **Date:** 2026-12-13
- **Phase:** Phase 5 (Integrations and mobile decision)

## Context
Routiq targets verified KIIT students using mobile browsers (`360px–430px` primary viewport). In Phases 0–4 we implemented:
- Foreground `navigator.geolocation.watchPosition` throttled to `>= 5s` or `>= 15m` during `IN_PROGRESS` trips (`ActiveTripView`).
- Explicit UI honesty badges (`LIVE`, `STALE`, `PAUSED`) driven by `visibilitychange` and a 10-second foreground polling fallback, paired with STOMP `/topic/groups/{groupId}` reconnect recovery.
- Safe-arrival escalation and optional **No-Smartphone SMS Trip Pass** for family contacts who do not install an app.

Browser PWAs cannot reliably run high-frequency background geolocation when iOS Safari or Android Chrome suspends background tabs or locks the screen.

## Decision
Keep Routiq as a **mobile-first Next.js PWA** for initial KIIT rollout rather than maintaining separate iOS/Android native apps now.

Re-open native development (Capacitor wrapper or native Kotlin/Swift background tracking service) **only if field reality tests (`docs/REALITY_TEST_PLAN.md`) trigger any of these thresholds**:
1. Over 30% of active KIIT campus trips lose foreground location updates for `> 90s` during normal pocketed travel before pickup/dropoff.
2. Safe-arrival or route-deviation Web Push notifications fail delivery on primary student Android/iOS devices, making SMS fallback insufficient.
3. University transport policy requires always-on driver telemetry independent of browser screen state.

## Consequences
- Zero App Store / Play Store review delays or dual codebase maintenance during initial pilot.
- Backend APIs, PostGIS ping validation, STOMP topics, and SMS safety escalation remain mobile-client agnostic so a native wrapper can reuse `/api/v1/**` and `/ws` unchanged if triggered later.
