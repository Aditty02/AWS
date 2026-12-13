# Routiq Mobile-First Screen Map, Onboarding, System Architecture & Ping Audit

This document locks in the **mobile-first (`360px–430px`)** screen inventory, low-friction onboarding flow, system-architecture checks, and active-trip location ping contract so all agents implement the MVP consistently.

---

## 1. Screen Count & Priority (Mobile-First PWA)

All student-facing journeys are designed for a mobile portrait viewport (`360px–430px`, 44px minimum touch targets, bottom thumb-zone primary CTAs) and scale cleanly to desktop. Only `/admin` is desktop-first.

### MVP Screens (10 routes total: 9 student mobile-first + 1 admin)

| # | Route | Primary Role | Purpose & Mobile Layout |
|---|---|---|---|
| 1 | `/` | Public / Student | Value prop, eligibility summary, **Offer a ride** / **Find a ride** / **Sign in** |
| 2 | `/sign-in` | Unverified | University email entry + Firebase email-link trigger (plus `/verify-email` callback handling) |
| 3 | `/onboarding` | New Student | 1-screen profile basics (`display_name`), optional private group preference, explicit privacy/safety consent |
| 4 | `/dashboard` | Student | Mobile bottom-tab home: upcoming trips, pending proposals badge, quick **Find a ride** / **Offer a ride** |
| 5 | `/rides/find` | Rider | Origin/destination Mapbox picker, time window, seats needed, candidate list + road ETA/detour |
| 6 | `/rides/offer` | Driver | Vehicle picker (inline add-vehicle drawer if none), route, seats, max detour, departure window |
| 7 | `/matches/[id]` | Driver / Rider | Explainable match card, pickup point, cost-sharing cap, explicit **Accept** / **Decline** |
| 8 | `/groups/[id]` | Confirmed Group | Confirmed members, pickup point, route preview, cancel/report/block, driver **Start trip** |
| 9 | `/trips/[id]` | Active Trip | Full-bleed Mapbox map + bottom sheet: live/stale GPS badge, **Stop sharing**, pickup/dropoff, **Reached safely?** |
| 10 | `/profile` | Student | Privacy settings, private preferences, vehicles, verified emergency contact, notification inbox |
| — | `/admin` | Admin (desktop-first) | Moderation queue, student status, allowed email domains, verified pickup points |

*(Note: `/verify-email` is the email-link landing handler feeding directly into `/onboarding` or `/dashboard`, keeping the perceived student screen count tight. `/timetable` is deferred to **Phase 4 / V1** per `ROADMAP.md`.)*

---

## 2. Mobile Onboarding Flow (3 Friction-Minimized Steps)

1. **Email & Verification (`/sign-in` -> `/verify-email`):**
   - Student enters university email -> client format feedback -> Firebase sends passwordless email link.
   - Deep-link returns to `/verify-email`, exchanges Firebase ID token with Spring Boot (`GET /api/v1/me`), and validates verified email + server domain allowlist.
2. **Profile & Explicit Consent (`/onboarding`):**
   - Single mobile screen: `display_name`, optional/private `group_preference` (`MIXED`, `WOMEN_ONLY`, `MEN_ONLY`), and required acceptance of privacy, active-trip-only location sharing, and safety limitations.
   - **Rule:** Do **not** prompt for browser geolocation (`navigator.geolocation`) or vehicle registration during onboarding.
3. **First Action (`/dashboard`):**
   - Student lands on `/dashboard` with **Find a ride** and **Offer a ride** buttons. Vehicle registration is prompted inline only when a student first chooses **Offer a ride**.

---

## 3. System Architecture Check & Phase 1–3 Guardrails

### Verified strengths in Phase 0
- Single deployable Spring Boot `4.2.0` modular monolith (`13` feature packages) + PostgreSQL `19` + PostGIS `3.7` + Flyway `V1`–`V3`.
- No Redis/Kafka/microservices in MVP; PostgreSQL row locking (`SELECT ... FOR UPDATE`), `uq_ride_group_member`, and `idempotency_keys` enforce seat safety.
- `RoutingProvider` isolates Mapbox Directions/Matrix/Map Matching from domain and controller layers.

### Architectural items to enforce in Phases 1–3
1. **WebSocket STOMP security (`WebSocketConfig`):** Add a `ChannelInterceptor` on `CONNECT` (verify Firebase Bearer token) and `SUBSCRIBE` (verify the authenticated student is a confirmed member of `groupId` for `/topic/groups/{groupId}`).
2. **Scheduled cleanup jobs:** Add `@Scheduled` tasks for:
   - Deleting expired `location_pings` (`WHERE expires_at < now()`).
   - Deleting expired `idempotency_keys` (`WHERE expires_at < now()`).
   - Expiring stale `match_proposals` and `ride_offers`.
3. **Transactional outbox / event persistence:** Persist state changes and `ride_events` / `notifications` in PostgreSQL before broadcasting WebSocket hints; clients always refetch REST state on reconnect or sequence gaps (`hasSequenceGap`).
4. **Rate limiting:** Apply server-side rate limits on sign-in/OTP, match-search, report endpoints, and location pings.

---

## 4. Active-Trip Location Ping & Route-Deviation Contract

### Who pings and when
- Location sharing is **off by default** and starts **only** when a confirmed group enters `IN_PROGRESS` on `/trips/[id]` and the student grants permission.
- **Driver pings** represent the vehicle along the route (pickup ETA, live map, and route-deviation evaluation).
- **Rider pings** (optional opt-in while `ACCEPTED` before `PICKED_UP`) assist pickup coordination; once marked `PICKED_UP`, the client stops sending redundant rider pings to save battery and prevent conflicting vehicle markers.

### Browser (PWA) collection rules
- Use `navigator.geolocation.watchPosition` with `{ enableHighAccuracy: true, maximumAge: 5000, timeout: 10000 }`.
- Throttle uploads to **every 5–10 seconds** or **15–25 metres** of movement (whichever comes first).
- Payload to `POST /api/v1/groups/{groupId}/location-pings`:
  - `latitude`, `longitude`, `accuracyMeters`, `recordedAt`, `sequenceNumber`.
- Listen to `document.visibilitychange` and network `online`/`offline`:
  - Clearly display **Live**, **Stale (>20s without fix)**, or **Paused (tab backgrounded / screen locked)**.
  - Optionally request `navigator.wakeLock.request("screen")` on `/trips/[id]` while sharing is active (with graceful fallback when unsupported).
  - Always show a visible **Stop sharing** button that immediately stops `watchPosition` and notifies the backend.

### Server validation & deviation debounce
- Verify JWT, active group membership, and `ride_groups.status = 'IN_PROGRESS'`.
- Enforce `uq_location_ping_seq` `(group_id, student_id, sequence_number)`, reject non-monotonic stale timestamps, and rate-limit bursts (max ~1 ping / 2s per member).
- Reject/suppress low-accuracy samples (e.g., `accuracy_m > 75m`) and implausible teleport jumps from triggering deviation alerts.
- **Route-deviation alert (`ROUTE_DEVIATION_REVIEW`):** Trigger only after **3+ consecutive good-accuracy samples** exceed the corridor threshold over 15–30 seconds and the vehicle is not stopped or re-routing. Notify members neutrally without accusing wrongdoing.
