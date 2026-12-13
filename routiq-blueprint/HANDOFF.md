# Routiq — Global Project Handoff & Phase Tracker

> **Purpose:** Single source of truth for any AI coding agent or developer resuming work on Routiq. Update this file whenever a phase/milestone changes or before ending a session.

**Last updated:** 2026-12-13  
**Active phase:** **Phases 0–3 complete — ready for Phase 4 (Routiq differentiators) + Playwright E2E / live Firebase & Mapbox keys**  
**Repository root:** `routiq-blueprint/`

---

## 1. Phase Status Summary (`docs/ROADMAP.md`)

| Phase | Scope | Status | Verification Evidence |
|---|---|---|---|
| **Phase 0 — Project foundation** | Next.js PWA + Spring Boot 4.2.0 modular monolith, Gradle 9.9.4 wrapper, PostgreSQL 19 + PostGIS 3.7 + Flyway `V1`–`V3`, health/logging/env validation, synthetic seeds, CI, `.env` / `.gitignore` | **DONE** | `.\gradlew.bat clean check integrationTest`, `flyway_schema_history` `V1`–`V3` applied, `01_dev_seed.sql` & `01_gis_test_fixtures.sql` loaded |
| **Phase 1 — Verified student & ride marketplace** | `/me`, `/me/profile`, `/me/preferences`, `/me/vehicles`, `/pickup-points`, `/routes/estimate` (`MapboxRoutingProvider`), `/ride-offers` + `/nearby`, `/ride-requests`, `IdempotencyService`, mobile-first 3-step onboarding & `/dashboard`, `/rides/find`, `/rides/offer`, `/profile` | **DONE** | Covered in full backend & frontend verification below |
| **Phase 2 — Matching & group orchestration** | Deterministic constraints + explainable ranking (`MatchingConstraintEvaluator`, `MatchingService`), `match_proposals` + `V4` migration + expiry scheduler, `SELECT ... FOR UPDATE` seat locking, `RideGroupController` (cancel, no-show, route), `SafetyController` (reports, blocks), `NotificationController`, STOMP `ChannelInterceptor` group auth, `/matches/[id]` & `/groups/[id]` UI + `RouteMap` + `useGroupRealtime` | **DONE** | `SeatConcurrencyIntegrationTest` proves 2 concurrent riders competing for 1 final seat allow exactly 1 (`seats_available == 0`); `StompAuthChannelInterceptorTest` (2/2), `MatchingConstraintEvaluatorTest` (2/2), `Phase2And3LifecycleIntegrationTest` |
| **Phase 3 — Active trip & safety foundation** | `/trips/[id]` active trip screen, `start`/`pickup`/`dropoff`/`complete` trip lifecycle, `LocationController` + `LocationPingValidator` + PostGIS `ST_DWithin` pickup geofences + `RetentionCleanupScheduler`, throttled `watchPosition` + `visibilitychange` freshness (`LIVE`/`STALE`/`SHARING_PAUSED`), safe-arrival `safety_checkins`, `AdminController` + `admin_audit_events` + `/admin` UI | **DONE** | `LocationPingValidatorTest` (3/3), `AdminAuthorizationTest` (1/1), `Phase2And3LifecycleIntegrationTest` (full trip + geofence + safe-arrival + cleanup + audit); frontend `typecheck`, `lint`, `jest` (4/4), `next build` (13 App Router entries / 12 pages) passed |
| **Phase 4 — Routiq differentiators** | Class-time autopilot + `/timetable`, missed-class rescue, meet-halfway pickup (approved public points + pedestrian/driving routing), multi-sample route-change alert debounce, privacy-bucketed demand heatmap (`>= 5` requests), fare lock/cap policy, Green score estimates | **NEXT** | Not yet started |
| **Phase 5 — Integrations & mobile decision** | No-smartphone SMS trip pass, native mobile decision if PWA background limits require, university APIs, multi-instance broker ADR | **NOT STARTED** | — |

---

## 2. Exact Latest Verification Results

- **Backend (`services/api`: `.\gradlew.bat clean check integrationTest`):**
  - Checkstyle (`checkstyleMain`, `checkstyleTest`): passed.
  - Unit / contract / WebMvc slice (`:test` — **19/19 passed**, 0 failed, 0 skipped):
    - `MapboxRoutingProviderContractTest`: 3/3
    - `LocationPingValidatorTest`: 3/3
    - `EmailDomainPolicyTest`: 2/2
    - `HealthAndSecurityTest`: 2/2
    - `MeControllerSecurityTest`: 2/2
    - `MatchingConstraintEvaluatorTest`: 2/2
    - `RoutiqPropertiesValidationTest`: 2/2
    - `StompAuthChannelInterceptorTest`: 2/2
    - `AdminAuthorizationTest`: 1/1
  - PostgreSQL 19 + PostGIS 3.7 integration (`:integrationTest` — **5/5 passed**, 0 failed, 0 skipped):
    - `PostgisMigrationIntegrationTest`: 2/2 (Flyway `V1`–`V4` + GiST indexes + `ST_DWithin`)
    - `Phase1RideMarketplaceIntegrationTest`: 1/1
    - `SeatConcurrencyIntegrationTest`: 1/1
    - `Phase2And3LifecycleIntegrationTest`: 1/1
- **Frontend (`apps/web`):**
  - `npm.cmd run typecheck`: passed.
  - `npm.cmd run lint`: passed (0 errors, 0 warnings).
  - `npm.cmd test`: **5/5** Jest tests passed (`env.test.ts`: public env + `kiit.ac.in` email validation + STOMP frame/sequence gap helpers).
  - `npm.cmd run build`: passed (`next build` 16.5.1, routes `/`, `/admin`, `/dashboard`, `/groups/[id]`, `/manifest.webmanifest`, `/matches/[id]`, `/onboarding`, `/profile`, `/rides/find`, `/rides/offer`, `/sign-in`, `/trips/[id]`, `/verify-email`).

### Open External / Browser Gates (What Is Needed From User)
- **GitHub sync note:** Phases 0–3 + `kiit.ac.in`-only domain lock pushed to `Aditty02/AWS` (`main`).
- **KIIT email domain lock:** Login and account creation are strictly locked to `@kiit.ac.in` (e.g. `25051606@kiit.ac.in`) in `ROUTIQ_ALLOWED_EMAIL_DOMAINS`, `EmailDomainPolicy`, `StudentAccountService`, and client auth UX (`isAllowedKiitEmail`).
- **External tokens needed for live auth & maps:**
  - Firebase: `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON_BASE64`, `NEXT_PUBLIC_FIREBASE_API_KEY`, `NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN`, `NEXT_PUBLIC_FIREBASE_PROJECT_ID` (with passwordless Email Link enabled in Firebase Console).
  - Mapbox: `MAPBOX_SERVER_TOKEN` (secret backend token) and `NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN` (URL-restricted browser token).
- **Later Phase 4–5 inputs:** Field-verified KIIT campus gate coordinates (via `/admin` or verified seed) and SMS provider credentials when implementing Phase 5 No-smartphone trip pass.
- **Browser E2E & field tests (`docs/REALITY_TEST_PLAN.md`):** Multi-context Playwright E2E specs (`tests/e2e/`) and consented physical device field runs remain to be added/executed once test auth & tokens are configured.

---

## 3. Verified Local Environment (Windows)

- **Java:** Temurin JDK `21.0.11+10-LTS` (`docs/adr/0001-phase0-java21-and-npm.md`).
- **Gradle:** `9.9.4` wrapper in `services/api` (`.\gradlew.bat`). Build output redirects to `%LOCALAPPDATA%\routiq-gradle-build\api` when running under `OneDrive`.
- **Jackson 3:** Spring Boot `4.2.0` injects `tools.jackson.databind.ObjectMapper`.
- **Node / Frontend:** Node `v24.18.0` + `npm.cmd` `11.16.0` (`apps/web`, Next.js `16.5.1`, **Jest + `ts-jest`**).
- **PostgreSQL + PostGIS:** PostgreSQL `19.0` + PostGIS `3.7` on `localhost:5432`, DB `routiq`, app user `routiq` / `change-me` (superuser `postgres` local password: `password`).
- **Environment files (gitignored):** `routiq-blueprint/.env` (imported via `spring.config.import`) and `routiq-blueprint/apps/web/.env.local`.

---

## 4. Next Concrete Tasks (Phase 4 Queue)

1. **Class-time autopilot & Missed-class rescue (`modules/timetable`, `/timetable`):**
   - CRUD endpoints for `timetable_entries` + evening suggestion job/API + 1-tap cancellation/delay rescue that re-runs matching and requires explicit participant re-confirmation.
2. **Meet-halfway pickup (`modules/matching`, `modules/geofencing`):**
   - Score approved `pickup_points` by pedestrian route + driver detour via `RoutingProvider.getMatrix` / `getRoute` (never midpoint alone).
3. **Route-change alert (`modules/location`):**
   - Compare sequential high-quality active-trip pings against `route_snapshots` geometry with a multi-sample consecutive debounce (`>= 3` samples) before emitting `ROUTE_DEVIATION_REVIEW`.
4. **Demand heatmap, Fare lock/cap, & Green score (`modules/analytics`, `modules/rides`):**
   - Coarse spatial/time bucketed `GET /api/v1/demand/heatmap` suppressing sparse buckets (`< 5` requests).
   - Documented cost-sharing cap (`locked_fare_policy` on `ride_groups`) with explicit re-acceptance on changes.
   - Documented Green score estimate calculations (clearly labeled as estimates).
5. **Playwright E2E (`tests/e2e/`):**
   - Multi-context driver + 2 riders + outsider specs at mobile (`390x844`) and desktop viewports.
