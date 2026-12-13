# Routiq — Shared-Ride Platform Blueprint

Routiq is a KIIT-focused, student-verified shared-ride platform. This repository pack contains the product scope, system design, GIS/navigation rules, reality-testing plan, security guidance, proposed API contract, and AI coding-agent instructions.

## Decisions

- **Web first:** Next.js + TypeScript as a responsive Progressive Web App (PWA).
- **Backend:** Java 25 + Spring Boot 4.2.x, built with Gradle Kotlin DSL and a Gradle 9.x wrapper.
- **Database:** PostgreSQL 18 + PostGIS.
- **Authentication:** Firebase Authentication, with server-side ID-token verification using Firebase Admin SDK.
- **Maps:** Mapbox GL JS in the browser; Mapbox Directions, Matrix and (where useful) Map Matching APIs behind the backend.
- **Realtime:** Spring WebSocket/STOMP (or a small typed WebSocket protocol) on one backend instance.
- **No Redis in the MVP.** PostgreSQL is the durable source of truth. Do not add Redis, Kafka, RabbitMQ or microservices without an approved architecture decision.

## Read in this order

1. `docs/PRODUCT_SPEC.md` — roles, user journeys and feature scope.
2. `docs/SYSTEM_DESIGN.md` — components, state machines, data model and repository structure.
3. `docs/GIS_AND_NAVIGATION.md` — geospatial query and actual-road navigation requirements.
4. `docs/REALITY_TEST_PLAN.md` — simulation, route replay and real-world acceptance tests.
5. `docs/SECURITY_AND_PRIVACY.md` — authentication, permissions, safety and data retention.
6. `docs/API_CONTRACTS.md` — initial endpoint contract.
7. `docs/ROADMAP.md` — MVP and later phases.
8. Root and nested `AGENTS.md` files plus `agents/*.md` — instructions for AI coding agents.

## Important product terminology

- **Student:** the verified account owner.
- **Driver / ride host:** a student offering a vehicle and seats for one trip.
- **Rider / passenger:** a student requesting a seat on one trip.
- A student can be a driver on one trip and a passenger on another. Driver and passenger are trip roles, not mutually exclusive account types.

## Local development prerequisites

- JDK 25.
- Gradle Wrapper committed with the project; do not require a globally installed Gradle.
- Node.js LTS compatible with the pinned Next.js release and the package manager selected by the repository.
- PostgreSQL 18 with a compatible PostGIS extension.
- Firebase project and Mapbox access tokens for integration testing.
- Redis is not required.

## Status

This is an engineering blueprint and agent-instruction pack, not an implemented application. Build the system incrementally from the MVP in `docs/ROADMAP.md`. Do not generate the whole application in one unreviewed code-generation pass.


---

# Routiq Product Specification

## 1. Product definition
Routiq helps verified KIIT students coordinate shared trips. A student can publish a ride with available seats or request a seat on a compatible ride. Routiq finds candidates using location, road-network travel time, departure window, destination compatibility, available seats and user-selected preferences. All participants explicitly accept a proposed group before it becomes confirmed.

Routiq is not a public taxi marketplace in the MVP. Treat any cost amount as a transparent cost-sharing estimate/cap, not a guaranteed commercial fare, unless the product later obtains the legal, operational and payment arrangements needed for that claim.

## 2. Terms: student vs driver vs rider

| Term | Meaning | Account type? |
|---|---|---|
| Student | A KIIT-verified account owner | Yes — base identity |
| Driver / ride host | Student offering a vehicle and seats for a particular trip | No — trip role |
| Rider / passenger | Student seeking a seat on a particular trip | No — trip role |
| Admin | Authorized operator/moderator with restricted tools | Yes — privileged role |

The same student may offer a ride on Monday and request a ride on Tuesday. Use UI actions **Offer a ride** and **Find a ride** rather than asking the student to register as a permanent driver or passenger.

## 3. Identity and onboarding
1. Student enters their university email.
2. Client checks format for immediate feedback; backend independently checks an administrator-configured allowed-domain list.
3. Firebase completes email ownership verification.
4. Client sends the Firebase ID token to the backend.
5. Backend verifies the token with Firebase Admin SDK, checks verified email and allowed domain, and creates/loads the student account.
6. Student completes profile and accepts privacy, location-sharing and safety terms.
7. Optional stronger eligibility check: compare roll number/enrolment against a university-approved roster or a one-time admin-managed eligibility list.

**Important:** Firebase web passwordless email authentication is email-link sign-in. It is not a built-in six-digit numeric email OTP entry flow. If Routiq requires a six-digit code, implement a separate server-validated OTP service with a mail provider, hashed OTP storage, short expiry, attempt limits and resend throttling. Do not pretend email-link verification is a numeric OTP.

Do not hardcode the university email suffix until KIIT confirms the correct student email domains. Some students may use different official aliases. Store the allowlist in server configuration/admin settings.

## 4. Core user journeys

### A. Find a ride (passenger)
- Choose origin, destination and departure time/window.
- Select seat count and optional preferences.
- See candidate offers with route-aware pickup, ETA, detour, estimated cost share and driver/vehicle details that are safe to disclose.
- Request to join; wait for driver and group confirmation.
- See confirmed pickup point and route.
- During an active trip, opt in to live location sharing.
- Complete arrival check-in; report/block if needed.

### B. Offer a ride (driver)
- Select vehicle, available seats, origin, destination and departure time.
- Choose acceptable detour/time limits and pickup flexibility.
- Review candidate passenger requests.
- Accept/reject proposals; do not silently add passengers.
- Confirm the group and the cost-sharing cap before the trip.
- Start trip; share live location while active; mark pickups/drop-offs and complete trip.

### C. Multi-person group lifecycle
A group has one driver and one or more passenger members, subject to seat capacity. A match is only a proposal until required participants accept. Every acceptance/cancellation is persisted and emitted as a durable event. A group must never exceed confirmed seat capacity.

## 5. Feature catalogue and priority

### MVP — must ship
- KIIT email verification and student profile.
- Offer a ride / Find a ride flows.
- Vehicle details and seat capacity.
- Manual origin/destination selection with Mapbox search/map selection.
- Mapbox road directions and route display; show distance and estimated duration.
- Geospatial nearby candidate search using PostGIS.
- Rule-based match scoring using departure window, road ETA, route detour, pickup walk distance, destination compatibility, preferences and seats.
- Multi-user ride group with explicit accept/decline and safe state transitions.
- Live ride status and in-app updates over WebSocket.
- Active-trip location sharing with clear start/stop controls.
- Verified pickup-point list for initial campus gates/public meeting locations.
- Basic notification inbox; browser push as a progressive enhancement.
- Cancellation, no-show, report and block flows.
- Safe-arrival check after trip completion.
- Admin tools for student suspension, reports, allowed email domains, verified pickup points and basic trip moderation.
- Audit log for security/safety-sensitive actions.

### V1 — after the core loop is reliable
- **Class-time autopilot:** student enters weekly timetable; Routiq suggests matches for upcoming class-related journeys the previous evening. Timetable is user-entered initially; no unsupported promise of university-system integration.
- **Missed-class rescue:** student marks a cancellation/delay or changes their departure; system re-runs matching and requests participant confirmation before changing a confirmed group.
- **Meet-halfway pickup:** suggest only approved/public pickup points. Compare pedestrian access and driver detour using road-network directions, not geographic midpoint alone.
- **Route-change alert:** compare active GPS trace to planned route; alert only after multiple reliable off-route samples. PWA monitoring is best-effort while foreground/active.
- **Demand heatmap:** aggregate route/time demand into coarse cells and time buckets; hide sparse cells (initial privacy rule: show only buckets meeting a minimum group count, e.g. 5 requests).
- **Fare lock:** show a maximum student contribution before acceptance. Lock the cap only when the cost-sharing policy specifies who absorbs a shortfall if members leave; any changed cap requires explicit re-acceptance.
- **Green score:** estimate shared kilometres and avoided solo travel using a documented vehicle/emission-factor assumption. Label it as an estimate, not measured carbon savings.

### V2 — operational integrations
- **No-smartphone trip pass:** SMS trip summary to a nominated contact with explicit consent. Requires an SMS provider, delivery-status handling, rate limits and a contact verification step.
- More reliable background tracking and push notifications through native Android/iOS apps if user testing shows PWA limitations are unacceptable.
- Optional university roster or timetable integration after written permission and API access.
- Payments only after legal/compliance review and a separate product decision.

## 6. Preferences and privacy
- Preference options may include women-only, men-only or mixed groups, plus optional non-gender preferences such as luggage, accessibility, smoking policy and conversation preference.
- Make gender data voluntary, private and purpose-limited. Do not expose a student's gender or preference publicly. Apply compatibility rules on the server and explain when no match exists.
- A preference is a matching constraint, not a safety guarantee.
- Do not expose a user's exact live location before the group is confirmed and the trip is active.
- Allow users to stop sharing and leave a trip, with an appropriate event to the group.

## 7. Matching policy
Use deterministic constraints first; do not use an LLM to decide whether a ride is safe or compatible.

Hard constraints:
- Same verified campus cohort/eligibility policy.
- Time window overlap.
- Seat capacity after pending/accepted reservations are accounted for.
- User-selected group preferences are compatible.
- Maximum pickup walk and driver detour limits.
- Offer/request is active and not expired.

Soft score inputs:
- Road ETA from pickup to pickup.
- Detour added to driver's existing route.
- Passenger walking time to approved pickup point.
- Destination route overlap / destination offset.
- Departure-time difference.
- Number of stops and total added travel time.

Return an explanation: “Matched because pickup is 4 minutes away, departure differs by 8 minutes, and estimated detour is 6 minutes.” Values must come from actual route calculations. Keep weights/thresholds configurable and tune them from field tests.


---

# Routiq System Design

## 1. Architecture

```mermaid
flowchart TB
  U[Student browser / installed PWA] --> N[Next.js + TypeScript]
  N -->|Firebase sign-in| F[Firebase Authentication]
  N -->|HTTPS REST + WSS| API[Spring Boot modular monolith]
  N --> M[Mapbox GL JS]
  API -->|verify ID token| F
  API --> PG[(PostgreSQL + PostGIS)]
  API --> MB[Mapbox Directions / Matrix / Map Matching]
  API --> PUSH[Web Push / email adapter]
  API --> ADM[Admin endpoints]
```

The browser renders the interface and map. Spring Boot owns authorization, matching, trip state, pricing rules, safety workflows and provider calls. PostgreSQL/PostGIS is the only persistent source of truth. Mapbox is an external routing/map provider, not the database for Routiq users or rides.

## 2. Stack

| Layer | Choice | Responsibility |
|---|---|---|
| Web | Next.js App Router + TypeScript | Responsive PWA, screens, map, session handling |
| UI | Tailwind CSS + accessible component primitives | Consistent responsive UI |
| Identity | Firebase Authentication | Email ownership/passwordless sign-in |
| Backend | Java 25 + Spring Boot 4.2.x | API, domain rules, security, orchestration |
| Build | Gradle 9.x, Kotlin DSL, committed Wrapper | Reproducible backend build |
| Persistence | PostgreSQL 18 | Durable relational state |
| GIS | PostGIS | Spatial indexes, proximity, geofence and geometry queries |
| Migration | Flyway | Versioned schema changes |
| Realtime | Spring WebSocket | Active trip/group events |
| Mapping | Mapbox GL JS | Browser map rendering and user map interaction |
| Routing | Mapbox Directions + Matrix; Map Matching selectively | Road route geometry, ETA and GPS trace snapping |
| Testing | JUnit 5, Spring Test, Playwright, Vitest/Jest | Unit, integration and browser tests |

Confirm exact patch versions when creating the repository and pin them in lockfiles/wrappers. The official Spring Boot system-requirements page currently documents Java 17–27 and Gradle 8.14+/9.x compatibility for Spring Boot 4.2.0; Gradle's compatibility matrix documents Java 25 support from Gradle 9.1 onward. Do not use an unpinned system Gradle.

## 3. Modular monolith boundaries

Keep one deployable backend, with feature modules and explicit boundaries:

- `auth`: Firebase token verification, session principal, student eligibility.
- `students`: student profiles and privacy settings.
- `vehicles`: vehicle ownership, capacity and verification status.
- `rides`: ride offers, passenger requests, trip lifecycle and membership.
- `matching`: candidate filtering, compatibility constraints, scoring and match proposals.
- `location`: permission, location pings, freshness and retention.
- `navigation`: Mapbox adapters, route snapshots, ETA and route geometry.
- `geofencing`: pickup/dropoff zones and entry/exit evaluation.
- `safety`: contacts, safe-arrival prompts, reports, blocks and SOS workflow.
- `notifications`: in-app inbox, WebSocket events, browser push and later SMS adapter.
- `timetable`: weekly schedule and class-time suggestions.
- `analytics`: aggregated demand and green-score calculations.
- `admin`: reports, account restrictions, configuration and verified pickup points.

Inside each feature, use `api`, `application`, `domain`, and `infrastructure` packages where helpful. Cross-feature calls should use application interfaces/events, not reach into another feature's repository implementation.

## 4. Ride state machines

### Ride offer
`DRAFT -> PUBLISHED -> MATCHING -> CONFIRMED -> IN_PROGRESS -> COMPLETED`

Terminal alternatives: `CANCELLED`, `EXPIRED`. A published offer may return to `PUBLISHED` if a proposal is rejected, provided it still has seats and time remains.

### Match proposal
`PROPOSED -> ACCEPTED_BY_DRIVER -> ACCEPTED_BY_RIDER(S) -> CONFIRMED`

Alternative states: `REJECTED`, `EXPIRED`, `WITHDRAWN`. For a group with multiple passengers, confirmation requires the driver's approval and each included passenger's approval. Apply an expiry window.

### Trip member
`REQUESTED -> ACCEPTED -> PICKED_UP -> DROPPED_OFF`

Alternative states: `REJECTED`, `CANCELLED`, `NO_SHOW`. State changes must be validated against the parent trip state.

Do not let the browser set arbitrary states. Use explicit transition commands and enforce them in the application/domain layer plus database constraints where appropriate.

## 5. Concurrency and seat correctness — no Redis

- PostgreSQL is authoritative for seats and trip state.
- On join/accept, start a transaction, lock the relevant ride-offer row (`SELECT ... FOR UPDATE`), recalculate remaining capacity, write membership and event, then commit.
- Add unique constraints to prevent duplicate active membership for a user/ride.
- Use idempotency keys for create/join/accept/start/cancel requests.
- Never decrement seats solely in browser state or Redis (Redis is not in the MVP).
- Persist a notification/event row in the same database transaction. WebSocket messages are delivery hints; after reconnect, clients reload authoritative state via REST.
- Use one backend instance for the MVP's in-memory WebSocket broker. If multiple backend instances are introduced, add a broker/shared event transport through a reviewed ADR. Do not silently scale replicas while assuming local WebSocket sessions are shared.

## 6. Data model (initial)

| Table | Core fields / purpose |
|---|---|
| `students` | id, firebase_uid, university_email, verified_at, status, created_at |
| `student_profiles` | student_id, display_name, avatar_ref, optional preferences, privacy flags |
| `vehicles` | id, owner_student_id, type, make/model (optional), color, registration verification status, seat_capacity |
| `ride_offers` | id, driver_student_id, vehicle_id, origin geography, destination geography, departure window, seats, detour limits, status |
| `ride_requests` | id, rider_student_id, origin/destination geography, time window, seats_needed, preferences, status |
| `match_proposals` | id, offer_id, score, explanation JSON, expiry, status, route estimate snapshot |
| `ride_groups` | id, offer_id, route snapshot, locked fare policy/cap, lifecycle status |
| `ride_group_members` | id, group_id, student_id, trip_role, seats_reserved, consent/status, joined_at |
| `route_snapshots` | id, provider, profile, geometry LineString, distance_m, duration_s, fetched_at, provider_payload_hash |
| `location_pings` | id, group_id, student_id, point geography, accuracy_m, recorded_at, expires_at |
| `pickup_points` | id, name, point geography, verification state, access notes, active hours |
| `geofences` | id, name, point/polygon geography, radius_m or geometry, purpose, enabled |
| `timetable_entries` | student_id, weekday, start/end, campus location, optional class label |
| `safety_contacts` | student_id, contact name/phone, verified_at, consent flags |
| `safety_checkins` | group_id, student_id, prompted_at, response_at, outcome |
| `reports` / `blocks` | reporter, subject, trip reference, reason, status |
| `notifications` | recipient, type, payload, read_at, created_at |
| `ride_events` | aggregate_id, event_type, payload, created_at, actor_id |
| `admin_audit_events` | actor, action, target, reason, created_at |

GIS columns should use `geography(Point,4326)` for meter-based proximity, and `geometry(LineString,4326)` for route shapes where geometry operations/rendering are required. Add GiST indexes. Do not store a student's continuous location outside active trips. Apply scheduled deletion of expired `location_pings`.

## 7. API and realtime shape

REST is authoritative. WebSocket sends small event messages such as `RIDE_MEMBER_ACCEPTED`, `PICKUP_CHANGED`, `TRIP_STARTED`, `LOCATION_UPDATED`, `ROUTE_DEVIATION_REVIEW` and `TRIP_COMPLETED`. A client must fetch state after a reconnect or event sequence gap.

Suggested channels:
- `/ws` authenticated WebSocket endpoint.
- `/topic/groups/{groupId}` group events, with server-side membership authorization.
- `/user/queue/notifications` private notifications.

Never authorize a subscription by trusting a group id from the client. Verify current group membership on connect/subscribe and on every sensitive message.

## 8. Frontend routes

- `/` landing/eligibility overview.
- `/sign-in`, `/verify-email`, `/onboarding`.
- `/dashboard` upcoming trips and demand summary.
- `/rides/find` find a ride.
- `/rides/offer` offer a ride.
- `/matches/[id]` review and accept a match proposal.
- `/groups/[id]` confirmed group and participants.
- `/trips/[id]` active trip map, pickup/dropoff, safe-arrival.
- `/timetable` class timetable and suggestions.
- `/profile` privacy, preferences, vehicle and emergency contact.
- `/admin` restricted moderation and configuration.

## 9. Repository structure

```text
routiq/
├── AGENTS.md
├── README.md
├── .env.example
├── docs/
│   ├── PRODUCT_SPEC.md
│   ├── SYSTEM_DESIGN.md
│   ├── GIS_AND_NAVIGATION.md
│   ├── REALITY_TEST_PLAN.md
│   ├── SECURITY_AND_PRIVACY.md
│   ├── API_CONTRACTS.md
│   ├── ROADMAP.md
│   └── adr/
├── agents/
│   ├── backend-agent.md
│   ├── frontend-agent.md
│   ├── gis-routing-agent.md
│   ├── matching-agent.md
│   ├── qa-reality-agent.md
│   └── security-agent.md
├── apps/
│   └── web/
│       ├── AGENTS.md
│       ├── public/
│       └── src/
│           ├── app/
│           ├── components/
│           ├── features/{auth,rides,matches,groups,trips,timetable,profile,admin}/
│           ├── hooks/
│           ├── lib/{api,firebase,mapbox,realtime}/
│           └── types/
├── services/
│   └── api/
│       ├── AGENTS.md
│       ├── build.gradle.kts
│       ├── settings.gradle.kts
│       └── src/
│           ├── main/java/in/routiq/
│           │   ├── RoutiqApplication.java
│           │   ├── config/ common/
│           │   └── modules/{auth,students,vehicles,rides,matching,location,navigation,geofencing,safety,notifications,timetable,analytics,admin}/
│           ├── main/resources/{application.yml,db/migration/}
│           └── test/java/in/routiq/{unit,integration,contract}/
├── database/
│   ├── AGENTS.md
│   ├── seeds/
│   └── test-fixtures/
└── tests/
    ├── AGENTS.md
    ├── e2e/
    ├── gis-replay/
    └── fixtures/
```

## 10. Configuration and secrets

Use environment variables or secret manager values. Never commit `.env.local`, Firebase service-account JSON, Mapbox secret tokens, SMTP/SMS credentials or production coordinates. Frontend Mapbox public tokens must be URL-restricted and only have public scopes. Keep Directions/Matrix secret tokens on the backend if using server-side requests.


---

# Routiq GIS, Geofencing and Real Navigation Design

## 1. Separate the jobs

- **Mapbox GL JS:** render the map, route line, pickup markers, group markers and user-selected map points in the browser.
- **Mapbox Directions API:** calculate an actual route on the road/path network; return route geometry, distance, duration, legs and steps.
- **Mapbox Matrix API:** efficiently compare road-network travel times/distances for multiple candidate pickup/dropoff points.
- **Mapbox Map Matching API:** snap noisy GPS traces to likely road/path geometry for route analysis. It is not the primary navigation route engine.
- **PostGIS:** find nearby offers, requests, pickup points and geofence candidates using indexed spatial queries.

Do not calculate a route by drawing a straight line between two coordinates. Straight-line distance may be used only as a cheap first-stage filter, never as the displayed road distance, ETA, fare basis or detour proof.

## 2. Spatial data conventions
- Store points as `geography(Point,4326)` when distance thresholds are in metres.
- Store route lines as `geometry(LineString,4326)` with SRID explicitly set.
- Add GiST indexes to spatial columns.
- Use `ST_DWithin(origin_geog, query_geog, radius_m)` for nearby candidate filtering; PostGIS documents that this predicate can use available spatial indexes.
- Use `ST_Intersects`, `ST_Covers` or `ST_Within` for configured polygon/geofence logic, after verifying coordinate order and SRID.
- Coordinates sent to Mapbox are longitude,latitude. Be explicit: GeoJSON coordinates are `[longitude, latitude]`.

Example candidate filter (illustrative SQL; adapt aliases/types to the migration):

```sql
SELECT id, driver_student_id
FROM ride_offers
WHERE status = 'PUBLISHED'
  AND departure_window && tstzrange(:from_time, :to_time, '[]')
  AND ST_DWithin(origin_geog, :search_point::geography, :pickup_radius_m)
ORDER BY lower(departure_window)
LIMIT 100;
```

This finds candidates near the origin only. It does not prove a road-compatible match. Continue with route ETA/detour evaluation.

## 3. Matching pipeline with real road costs

1. **Coarse database filter:** active offers/requests, time overlap, nearby pickup using PostGIS.
2. **Candidate cap:** retain a bounded set; do not send every student coordinate to a provider.
3. **Road-network matrix:** use Mapbox Matrix to estimate candidate pickup travel times and relevant destination relations. Respect the provider's coordinate/element limits and current pricing.
4. **Full route checks:** call Directions for promising candidates, using the actual driver route and candidate stops/waypoints. Calculate added distance/time and return geometry/steps.
5. **Pickup selection:** compare approved pickup points using walking and driving routes. A geometric midpoint is not necessarily reachable or safe.
6. **Compatibility constraints:** time window, seat count, user preferences, max walk, max detour and maximum stop count.
7. **Explainable ranking:** persist the route-estimate snapshot and human-readable reason for the proposal.
8. **Revalidate on acceptance:** route, seats, offer status and time may have changed. Recalculate or validate a fresh-enough snapshot before confirming.

Cache only where allowed by Mapbox terms and the product's freshness requirements. Store only necessary route summaries/geometry and record provider, profile, timestamp and version/fingerprint. Review provider licensing and retention rules before persisting or redistributing provider data.

## 4. Real navigation vs route display

For MVP, Routiq provides route guidance on the web map, not a promise of a fully featured native turn-by-turn navigation engine:
- Draw Directions route geometry.
- Display next-step text from returned route steps where available.
- Show current user position and distance to pickup/destination.
- Allow external navigation handoff as an optional fallback.
- Record live location only after the student explicitly starts/shares an active trip.

Browser geolocation requires a secure context (HTTPS) and user permission. A PWA/browser may throttle or suspend work when backgrounded or the device is locked. Therefore:
- Do not advertise guaranteed background GPS tracking or guaranteed off-route alerts in the web MVP.
- Explain that live sharing works best while the trip screen remains active.
- If robust background tracking becomes a hard requirement, build a native Android app with background-location permission and platform-specific lifecycle handling.

## 5. Location ping contract

Suggested starting behavior (tune from field tests):
- Send a ping every 5–10 seconds while the trip screen is active, or after meaningful movement (for example 15–25 metres), whichever comes first.
- Include `latitude`, `longitude`, `accuracyMeters`, `recordedAt`, `sequenceNumber` and active `groupId`.
- Server checks token, group membership, active trip state, timestamp freshness, plausible speed/jump and accuracy threshold.
- Reject or mark low-quality points; do not trigger safety alerts from one noisy sample.
- Broadcast only to confirmed group members.
- Keep short-lived pings with an expiry time; aggregate/retain only what a documented safety or dispute policy requires.
- Stop sharing immediately on trip completion, cancellation or user opt-out.

## 6. Route deviation logic

- Compare a sequence of GPS samples against the planned route, not one sample against one line.
- Consider GPS accuracy, road-parallel geometry and expected route progress.
- Optionally map-match a cleaned trace; Mapbox recommends roughly five-second sampling for suitable map-matching traces and documents a 100-coordinate request limit.
- Trigger a review/alert only after a configurable number of consecutive good-quality samples exceed the corridor threshold and the vehicle is not plausibly stopped/re-routing.
- Re-run Directions if the user explicitly chooses Re-route or if the system supports automatic re-routing.
- Notify trip members with neutral wording: “The current location appears to differ from the planned route. Check the route.” Avoid implying wrongdoing.
- Record the decision basis and let a user dismiss false positives.

## 7. Geofences and pickup safety

- Begin with admin-curated campus gates and public pickup points, each with verified coordinates, name, access notes and active status.
- Use PostGIS to detect whether a fresh ping is within the configured radius/polygon.
- Geofence radius is a configurable parameter, not a universal constant. Test GPS drift at each pickup point.
- A pickup point must be public, accessible and approved by the operator; do not automatically suggest an isolated road shoulder or private property.
- For Meet-halfway, score candidates by pedestrian route, driver detour, public accessibility and operating hours. Do not use geometric midpoint alone.

## 8. Mapbox integration boundary

Create a backend interface such as:

```java
public interface RoutingProvider {
    RouteResult getRoute(RouteRequest request);
    TravelMatrix getMatrix(MatrixRequest request);
    MatchedTrace matchTrace(TraceRequest request);
}
```

Mapbox implementation sits in `modules/navigation/infrastructure/mapbox`. Controllers and matching domain code must not construct raw Mapbox URLs. Use typed requests/responses, timeouts, retries only for safe idempotent reads, bounded concurrency, request correlation IDs and provider error mapping.

Use two token classes:
- Public, URL-restricted browser token for Mapbox GL JS.
- Secret server token for server-side Directions/Matrix/Matching calls, kept out of frontend bundles.

## 9. GIS test dataset

Create a non-production seed fixture containing:
- KIIT campus gates/approved pickup points, after manually validating coordinates.
- Nearby public points chosen by the team for field testing.
- Synthetic students and ride offers with deterministic coordinates.
- Known one-way-road and detour cases.
- GPS replay traces collected with tester consent.

Never invent coordinates and label them as verified. Put `source`, `verified_by`, `verified_at` and notes on curated campus points.


---

# Routiq Reality Testing and Navigation Validation Plan

## 1. Testing principle
A route that looks plausible on a map screenshot is not proof that it is navigable. Routiq must validate actual road/path routing, pickup accessibility, location quality, route deviations and multi-user state using both deterministic tests and controlled field runs.

## 2. Test layers

### A. Unit tests (fast, every change)
- Match constraints: time windows, seat count, preferences, max walk/detour.
- State machines: valid and invalid offer/proposal/group/member transitions.
- Fare cap: group changes, participant dropouts and explicit re-acceptance.
- Geofence math and freshness rules.
- Route-deviation debounce using a synthetic trace.
- Green-score formula using explicit assumptions.

### B. Database integration tests
- Run migrations against PostgreSQL with PostGIS enabled.
- Verify GiST indexes and SRIDs.
- Test `ST_DWithin` candidate queries at just-inside and just-outside boundaries.
- Test `SELECT ... FOR UPDATE` under concurrent requests.
- Launch two concurrent attempts for the final seat; exactly one must succeed.
- Verify idempotent retries do not create duplicate memberships or notifications.
- Test expired location-ping cleanup.

### C. Provider contract tests
- Use WireMock or recorded sanitized fixtures for Mapbox Directions, Matrix and Map Matching responses.
- Test no-route, partial-route, provider timeout, rate-limit and malformed-response behavior.
- Test retries only for idempotent reads; never retry a user-facing state transition blindly.
- Keep a separate small staging smoke suite that calls real Mapbox APIs. Do not call paid/provider APIs on every unit-test run.

### D. Browser E2E tests
Use Playwright with two or more independent browser contexts:
- Student A offers a ride.
- Student B and C request seats.
- Driver accepts; passengers accept.
- All clients see the same confirmed group and route.
- One participant cancels; seats and fare cap recalculate according to policy.
- A full group rejects an additional passenger.
- A non-member cannot subscribe to a group's WebSocket stream or read its location.
- Reload/reconnect; client recovers from REST and does not depend on missed WebSocket events.

### E. Real-world field tests
Run only with informed, consenting student testers and a safety plan. Do not use real participant data in public demos.

1. Manually verify a small list of public campus pickup points and their coordinates.
2. Select repeatable routes from campus pickup points to destinations chosen by the test team (for example, a public transit hub or another public landmark). Record the chosen route, departure time, Mapbox profile and weather/traffic context.
3. Have a consenting tester follow the displayed route using the web app in the foreground.
4. Record anonymized GPS traces at a suitable sampling interval, accuracy and timestamp; remove direct identifiers.
5. Compare planned route geometry with observed trace, but do not expect GPS points to lie exactly on the road centreline.
6. Repeat at different times and on different devices/network conditions.
7. Test pickup accessibility on foot. A route is not acceptable merely because the coordinate is close in a straight line.
8. Test a deliberate safe deviation (where permitted), a GPS outage, low accuracy, app tab backgrounding, screen lock and network reconnect.

## 3. Acceptance criteria (initial targets; tune after baseline)
- No ride group can reserve more passengers than vehicle capacity, even under concurrent requests.
- No unverified account can create/accept rides.
- No non-member can access trip location or private group data.
- Displayed road distance/ETA comes from a routing provider response, not straight-line distance.
- Every confirmed trip has a stored route snapshot and explicit participant acceptances.
- A single noisy GPS sample never creates a route-deviation alert.
- A route deviation is alerted only after the configured consecutive-sample rule is satisfied.
- If the browser suspends location sharing, the UI clearly shows stale/offline status rather than displaying a falsely live marker.
- A WebSocket reconnect restores the correct state using REST.
- Every tested campus pickup point is physically accessible to the intended user type during its stated hours.

## 4. Required GIS scenarios
- One-way road: reverse-direction ETA differs where the road network requires it.
- Road barrier/wall: nearby points on opposite sides must not be considered walkable just because the straight-line distance is small.
- Parallel roads: GPS on a parallel road should not cause a false route-deviation alert without repeated evidence.
- GPS drift: low accuracy must reduce confidence and suppress alerts.
- Detour: adding a passenger must produce a measurable road-network detour.
- No route: matching candidate is rejected or shown as unavailable, not assigned a fabricated ETA.
- Pickup point outside access hours: candidate is excluded.
- Traffic profile failure: fall back only if product policy permits, and clearly label the ETA source.

## 5. Reality-test record template

For every route test, store:
- Test ID and date/time.
- Origin/destination test fixture IDs (not a tester's home address).
- Device/browser/OS and permission state.
- Mapbox profile and request timestamp.
- Planned distance and duration.
- Observed travel duration and anonymized trace reference.
- GPS accuracy distribution and any missing samples.
- Pickup/dropoff accessibility result.
- Route issues, false alerts and network interruptions.
- Tester consent reference and data deletion date.

## 6. Release gate
Do not launch a feature called live route monitoring until foreground/background behavior has been tested honestly. Do not release route-change alerts or Safe-arrival escalation as a substitute for emergency services. Publish a clear limitation and support contact.


---

# Routiq Security, Privacy and Safety Requirements

## 1. Authentication and authorization
- Use Firebase Authentication for email ownership verification.
- Backend verifies Firebase ID tokens using Firebase Admin SDK; never trust a UID or `emailVerified` boolean sent in a request body.
- Validate token signature, project/audience, issuer, expiry and verified-email status using the Admin SDK.
- Enforce university domain/eligibility on the server for every account creation and session.
- Keep domain allowlists configurable. A domain match proves control of an address, not current enrolment; support a roster/admin-approved eligibility check if required.
- All normal authenticated users have base `STUDENT` status. Trip role (`DRIVER` or `RIDER`) is contextual. Admin authorization is separate and audited.
- Use object-level authorization for every ride, group, location and contact endpoint.

## 2. Firebase email link vs numeric OTP
Firebase's standard web passwordless email flow sends a sign-in link containing a one-time code. A user does not normally type a six-digit numeric code into the Firebase web flow. If numeric OTP is a hard requirement, build a separate OTP challenge with:
- cryptographically secure random code;
- HMAC/hash storage, never plaintext;
- short expiry (e.g. 5 minutes);
- maximum attempts and resend cooldown;
- per-email/IP/device rate limits and abuse monitoring;
- one-time consumption and replay protection;
- generic responses that do not reveal whether an email is registered.

## 3. Location privacy
- Location permission is requested only when the user starts a relevant flow; explain why it is needed.
- Live location is off by default and only shared for a confirmed, active trip.
- Stop sharing on trip end/cancel or user opt-out.
- Only confirmed group members and authorized safety workflows can see active trip location.
- Never publish precise student movements in the demand heatmap.
- Expire raw location pings on a defined short retention schedule. Keep aggregate trip metrics only when they cannot be used to reconstruct an individual's movement.
- Do not collect background location in the PWA; the web client is best-effort while active.

## 4. Personal and sensitive preferences
- Keep gender and group preferences optional, private and purpose-limited.
- Do not show a student's private preference to other users.
- Do not infer gender from a name, photo or email.
- Users can change preferences and delete optional profile fields.
- Make clear that a group preference is not identity verification or a guarantee of safety.

## 5. Driver and vehicle trust
- Display only verified/approved vehicle fields needed to identify the car at pickup.
- Define what “verified driver” and “verified vehicle” mean before using those labels. Do not display verification badges without a real process.
- Allow reporting, blocking and removal from future matching.
- Do not expose personal phone/email by default. Use in-app contact relay or disclose only with explicit mutual consent.

## 6. Safe-arrival and emergency contact
- Contact details are private and visible only to the account holder and the specific authorized alert workflow.
- Verify the contact channel before enabling SMS escalation.
- Explain that alerts can fail due to network/provider issues and do not replace emergency services.
- Record consent, prompt time, response and escalation outcome.
- Provide an easy way to cancel an alert after the student confirms safety.

## 7. API and infrastructure security
- HTTPS/WSS only in production.
- Secrets in environment/secret manager, not source code or frontend bundles.
- Restrict public Mapbox tokens by origin and scope; keep server token secret.
- Validate input size, coordinates, time windows, pagination and uploaded content.
- Rate-limit sign-in, OTP, ride creation, matching, location pings and report endpoints.
- Protect WebSocket subscriptions with server-side group membership checks.
- Use parameterized SQL; inspect native GIS queries.
- Keep audit logs for admin actions and sensitive safety workflow access.
- Use dependency scanning, secret scanning and security headers.

## 8. Abuse and failure handling
- Detect repeated ride spam, fake requests, duplicate accounts and location spoofing patterns; route to review rather than silently banning on weak signals.
- Provide cancellation/no-show rules before the user confirms.
- Do not claim GPS or route deviation proves misconduct.
- Make provider outage, stale GPS and push/SMS delivery failure visible to users.


---

# Routiq Initial API Contract (proposed)

All endpoints are versioned under `/api/v1`. Authenticated calls use `Authorization: Bearer <Firebase ID token>`. Exact DTOs and validation annotations should be created with implementation; do not trust client-supplied ownership, role, fare, seat availability or match score.

## Identity and profile

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/me` | Resolve current verified student profile and permissions |
| `PATCH` | `/me/profile` | Update allowed profile fields |
| `GET` | `/me/preferences` | Read private matching preferences |
| `PUT` | `/me/preferences` | Update private preferences |
| `POST` | `/me/vehicles` | Register a vehicle owned by current student |

## Ride offers and requests

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/ride-offers` | Create and publish an offer after server validation |
| `GET` | `/ride-offers/{offerId}` | Read an offer if visibility/authorization permits |
| `POST` | `/ride-requests` | Create a passenger request |
| `GET` | `/ride-requests/{requestId}` | Read own request or authorized group context |
| `POST` | `/ride-offers/{offerId}/match-search` | Find compatible requests/candidates |
| `GET` | `/match-proposals/{proposalId}` | Review route, cost cap and compatibility explanation |
| `POST` | `/match-proposals/{proposalId}/accept` | Accept as authorized participant/driver |
| `POST` | `/match-proposals/{proposalId}/decline` | Decline proposal |

## Group and active trip

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/groups/{groupId}` | Read confirmed group for members |
| `POST` | `/groups/{groupId}/cancel` | Cancel/withdraw with policy validation |
| `POST` | `/groups/{groupId}/start` | Driver starts the trip |
| `POST` | `/groups/{groupId}/complete` | Driver completes trip |
| `POST` | `/groups/{groupId}/members/{memberId}/pickup` | Confirm passenger pickup |
| `POST` | `/groups/{groupId}/members/{memberId}/dropoff` | Confirm passenger drop-off |
| `POST` | `/groups/{groupId}/location-pings` | Submit active trip location ping |
| `GET` | `/groups/{groupId}/route` | Get authorized route snapshot/steps |
| `POST` | `/groups/{groupId}/safe-arrival-response` | Respond to arrival prompt |

## GIS and discovery

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/pickup-points?near=...` | List approved pickup points near a coordinate |
| `GET` | `/routes/estimate` | Server-side route estimate for a permitted preview |
| `GET` | `/demand/heatmap` | Privacy-filtered aggregate demand tiles |

## Admin and safety

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/reports` | Report a user/trip |
| `POST` | `/blocks` | Block another student |
| `GET` | `/admin/reports` | Admin-only moderation queue |
| `PATCH` | `/admin/students/{studentId}/status` | Admin-only account restriction with reason |
| `POST` | `/admin/pickup-points` | Admin-only add/update verified pickup point |

## Idempotency and errors
For create/join/accept/start/cancel operations, accept an `Idempotency-Key` header and persist the result for a bounded period. Return stable error codes such as `SEAT_CAPACITY_REACHED`, `OFFER_EXPIRED`, `PREFERENCE_MISMATCH`, `GROUP_NOT_CONFIRMED`, `LOCATION_SHARING_NOT_ACTIVE`, `NOT_GROUP_MEMBER`, `ROUTE_UNAVAILABLE` and `RATE_LIMITED`.

Never return another student's private email, phone, emergency contact, exact home location or raw historical location pings.


---

# Routiq Delivery Roadmap

## Phase 0 — project foundation
- Create Next.js PWA and Spring Boot modular monolith.
- Add Gradle Wrapper, format/lint/typecheck scripts and CI.
- Provision PostgreSQL + PostGIS and Flyway migrations.
- Configure Firebase dev project and Mapbox dev tokens.
- Add health checks, structured logs and environment validation.
- Add seed scripts for synthetic students, vehicles, pickup points and routes.

**Exit gate:** clean setup works from README on a second developer machine; migrations and basic tests pass.

## Phase 1 — verified student and ride marketplace
- Firebase sign-in, server token verification and KIIT eligibility policy.
- Student profile, vehicle registration and trip-role model.
- Create ride offer and passenger request.
- Mapbox address/map selection and road route estimate.
- PostGIS nearby candidate search.

**Exit gate:** two test students can create and discover a route-compatible offer/request.

## Phase 2 — matching and group orchestration
- Deterministic matching constraints and explainable ranking.
- Proposal/acceptance lifecycle and expiry.
- PostgreSQL row locking and capacity constraints.
- Group screens, WebSocket events, reconnect recovery.
- Cancellation/no-show/report/block.

**Exit gate:** concurrent-seat tests prove no overbooking; two or more passenger accounts can join one driver offer safely.

## Phase 3 — active trip and safety foundation
- Confirmed pickup point, route snapshot, active-trip screen.
- Foreground location pings and group-only location display.
- Pickup/dropoff geofence evaluation.
- Safe-arrival prompt and basic in-app notification.
- Admin-approved pickup points.

**Exit gate:** controlled field run completes with honest GPS freshness and route limitations displayed.

## Phase 4 — Routiq differentiators
- Class-time autopilot and timetable.
- Missed-class rescue.
- Meet-halfway pickup using approved locations and road/walking routes.
- Route-change alert with false-positive controls.
- Demand heatmap with privacy threshold.
- Fare cap and Green score with explicit formulas.

**Exit gate:** each feature has unit, integration, privacy and field acceptance tests.

## Phase 5 — integrations and mobile decision
- SMS trip pass.
- Native mobile app only if background tracking/push requirements cannot be met by PWA.
- University integrations only with permission and supported APIs.
- Reassess multi-instance backend and shared WebSocket broker. Add Redis or another broker only through an ADR backed by measured need.

## Not in MVP
- Microservices.
- Redis/Kafka/RabbitMQ.
- AI/LLM-driven matching decisions.
- Guaranteed background location tracking in a PWA.
- Payments or guaranteed fare insurance.
- Unverified “safe” pickup-point recommendations.
