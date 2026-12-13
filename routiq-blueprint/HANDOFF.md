# Routiq — Global Project Handoff & Phase Tracker

> **Purpose:** Single source of truth for any AI coding agent or developer resuming work on Routiq. Update this file whenever a phase/milestone changes or before ending a session.

**Last updated:** 2026-12-13  
**Active phase:** **Phase 1 complete — ready to start Phase 2 (Matching & Group Orchestration)**  
**Repository root:** `routiq-blueprint/`

---

## 1. Phase Status Summary (`docs/ROADMAP.md`)

| Phase | Scope | Status | Verification Evidence |
|---|---|---|---|
| **Phase 0 — Project foundation** | Next.js PWA + Spring Boot 4.2.0 modular monolith, Gradle 9.9.4 wrapper, PostgreSQL 19 + PostGIS 3.7 + Flyway `V1`–`V3`, health/logging/env validation, synthetic seeds, CI, `.env` / `.gitignore` | **DONE** | `.\gradlew.bat clean check integrationTest`, `flyway_schema_history` `V1`–`V3` applied, `01_dev_seed.sql` & `01_gis_test_fixtures.sql` loaded |
| **Phase 1 — Verified student & ride marketplace** | `/me`, `/me/profile`, `/me/preferences`, `/me/vehicles`, `/pickup-points`, `/routes/estimate` (`MapboxRoutingProvider`), `/ride-offers` + `/nearby`, `/ride-requests`, `IdempotencyService`, mobile-first 3-step onboarding & `/dashboard`, `/rides/find`, `/rides/offer`, `/profile` | **DONE** | Backend: `test` **11/11** (`EmailDomainPolicyTest`: 2, `HealthAndSecurityTest`: 2, `MeControllerSecurityTest`: 2, `RoutiqPropertiesValidationTest`: 2, `MapboxRoutingProviderContractTest`: 3) + `integrationTest` **3/3** (`PostgisMigrationIntegrationTest`: 2, `Phase1RideMarketplaceIntegrationTest`: 1) + Checkstyle passed; Frontend: `typecheck`, `lint`, `jest` **3/3**, `next build` (11 routes) passed |
| **Phase 2 — Matching & group orchestration** | Deterministic hard constraints + explainable soft scoring, `match_proposals` & explicit driver/rider accept/decline + expiry, `SELECT ... FOR UPDATE` seat locking concurrency tests, STOMP `ChannelInterceptor` group auth, `/matches/[id]` & `/groups/[id]` mobile UI, cancel/no-show/report/block | **NEXT** | Not yet started |
| **Phase 3 — Active trip & safety foundation** | `/trips/[id]` active trip map, throttled `watchPosition` foreground pings + `visibilitychange` freshness, pickup/dropoff geofences, safe-arrival check-in, admin pickup points, scheduled cleanup jobs | **NOT STARTED** | — |
| **Phase 4 — Routiq differentiators** | Class-time autopilot + `/timetable`, missed-class rescue, meet-halfway pickup, multi-sample route-change alert, privacy-bucketed demand heatmap, fare lock/cap, Green score estimates | **NOT STARTED** | — |
| **Phase 5 — Integrations & mobile decision** | No-smartphone SMS trip pass, native mobile decision if PWA background limits require, university APIs, multi-instance broker ADR | **NOT STARTED** | — |

---

## 2. Verified Local Environment (Windows)

- **Java:** Temurin JDK `21.0.11+10-LTS` (ADR `docs/adr/0001-phase0-java21-and-npm.md` aligns backend to Java 21 LTS; do **not** bump to Java 25 unless JDK 25 is installed).
- **Gradle:** `9.9.4` wrapper in `services/api` (`.\gradlew.bat`).
  - **OneDrive workaround:** `services/api/build.gradle.kts` redirects Gradle's build directory to `%LOCALAPPDATA%\routiq-gradle-build\api` when checked out under `OneDrive` to prevent OneDrive directory-delete locks.
  - **Jackson 3 note:** Spring Boot `4.2.0` auto-configures `tools.jackson.databind.ObjectMapper` (not `com.fasterxml.jackson.databind.ObjectMapper`).
- **Node / Frontend:** Node `v24.18.0` + `npm.cmd` `11.16.0` (`apps/web`, Next.js `16.5.1`, TypeScript, Tailwind CSS v4, **Jest + `ts-jest`** — do not switch to Rollup/Vitest on Windows because Application Control blocks `rollup.win32-x64-msvc.node`).
- **PostgreSQL + PostGIS:** PostgreSQL `19.0` + PostGIS `3.7` on `localhost:5432`, `psql` is on PATH.
  - Database: `routiq`, App Role: `routiq` / `change-me` (superuser `postgres` local password: `password`).
  - Synthetic seed data loaded from `database/seeds/01_dev_seed.sql` and `database/test-fixtures/01_gis_test_fixtures.sql`.
- **Environment files (gitignored):**
  - `routiq-blueprint/.env` — automatically imported by Spring Boot via `spring.config.import` in `services/api/src/main/resources/application.yml`.
  - `routiq-blueprint/apps/web/.env.local` — browser-safe `NEXT_PUBLIC_*` settings.
- **External credentials still pending from user (when ready for live auth/maps):**
  - `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON_BASE64`, `NEXT_PUBLIC_FIREBASE_*` (`ROUTIQ_FIREBASE_ENABLED=false` locally).
  - `MAPBOX_SERVER_TOKEN`, `NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN`.

---

## 3. Verification Commands (Copy-Paste)

```powershell
# Backend (Checkstyle + unit/contract tests + PostgreSQL/PostGIS integration tests)
Set-Location "c:\Users\aditt_\OneDrive\Desktop\AWS\routiq-blueprint\services\api"
.\gradlew.bat clean check integrationTest

# Frontend (Typecheck + ESLint + Jest + Next.js production build)
Set-Location "c:\Users\aditt_\OneDrive\Desktop\AWS\routiq-blueprint\apps\web"
npm.cmd run typecheck; npm.cmd run lint; npm.cmd test; npm.cmd run build
```

*(Note: use `npm.cmd` in Windows PowerShell because execution policy blocks `npm.ps1`.)*

---

## 4. Architecture & Design Decisions Locked

Read these before writing code:
- `AGENTS.md` (repo rules), `services/api/AGENTS.md`, `apps/web/AGENTS.md`, `database/AGENTS.md`, `tests/AGENTS.md`, `agents/mobile-pwa-agent.md`
- `docs/MOBILE_AND_PING_ARCHITECTURE.md` — **10 MVP routes** (9 mobile-first student routes + desktop-first `/admin`; `/timetable` in Phase 4), **3-step progressive onboarding** (no GPS prompt during onboarding), **STOMP `ChannelInterceptor` + `@Scheduled` cleanup guardrails**, and **active-trip `watchPosition` (`5–10s` / `15–25m`) + `visibilitychange` + 3-sample deviation debounce**.
- `docs/SYSTEM_DESIGN.md`, `docs/GIS_AND_NAVIGATION.md`, `docs/SECURITY_AND_PRIVACY.md`, `docs/API_CONTRACTS.md`.

### Non-negotiable invariants
1. **No Redis/Kafka/microservices in MVP** — PostgreSQL + PostGIS is the single source of truth.
2. **Student = account; Driver/Rider = per-trip role.**
3. **Never use straight-line distance as route ETA/distance/detour.** PostGIS `ST_DWithin` is only the coarse filter; road costs come from `RoutingProvider`.
4. **Never invent coordinates and label them verified** — synthetic fixtures stay `UNVERIFIED_SYNTHETIC`.
5. **Never claim a web PWA guarantees background GPS tracking.**

---

## 5. Next Concrete Tasks (Phase 2 Queue)

1. **Matching Engine (`modules/matching`):**
   - Implement deterministic hard constraints (cohort/eligibility, time overlap, available seats, private group preference compatibility, max walk & max detour) + Mapbox Matrix/Directions road cost calculation + explainable match score & reason text.
   - Persist `match_proposals` + `route_snapshots` with expiry window.
2. **Group Orchestration & Seat Concurrency (`modules/rides`):**
   - Implement `POST /api/v1/ride-offers/{offerId}/match-search`, `GET /api/v1/match-proposals/{proposalId}`, `POST /api/v1/match-proposals/{proposalId}/accept`, `POST /api/v1/match-proposals/{proposalId}/decline`, `GET /api/v1/groups/{groupId}`, `POST /api/v1/groups/{groupId}/cancel`.
   - Enforce `SELECT ... FOR UPDATE` on `ride_offers` when reserving seats and add a multi-threaded concurrency test proving two riders competing for the final seat never overbook.
3. **WebSocket STOMP Auth & Safety Flows (`config`, `modules/safety`, `modules/notifications`):**
   - Add STOMP `ChannelInterceptor` verifying Firebase token on `CONNECT` and `ride_group_members` membership on `SUBSCRIBE /topic/groups/{groupId}`.
   - Implement `/reports`, `/blocks`, and `notifications` persistence before WebSocket broadcast.
4. **Mobile UI & Playwright (`apps/web`, `tests/e2e`):**
   - Build `/matches/[id]` and `/groups/[id]` mobile-first views + interactive Mapbox GL JS map picker/route display when public token is configured.
   - Add Playwright multi-context E2E specs at mobile (`390x844`) and desktop viewports.
