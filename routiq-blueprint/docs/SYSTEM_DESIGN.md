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
