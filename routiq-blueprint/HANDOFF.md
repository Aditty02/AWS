# Routiq — Global Project Handoff & Phase Tracker

> **Purpose:** Single source of truth for any AI coding agent or developer resuming work on Routiq. Update this file whenever a phase/milestone changes or before ending a session.

**Last updated:** 2026-12-13  
**Active phase:** **All Phases 0–5 + AWS SDK v2 adapters & EC2 Ubuntu deployment kit complete — ready for live AWS + Firebase + Mapbox credentials & real live verification**  
**Repository root:** `routiq-blueprint/`

---

## 1. Phase Status Summary (`docs/ROADMAP.md`)

| Phase | Scope | Status | Verification Evidence |
|---|---|---|---|
| **Phase 0 — Project foundation** | Next.js PWA + Spring Boot 4.2.0 modular monolith, Gradle 9.9.4 wrapper, PostgreSQL 19 + PostGIS 3.7 + Flyway `V1`–`V3`, health/logging/env validation, synthetic seeds, CI, `.env` / `.gitignore` | **DONE** | `.\gradlew.bat clean check integrationTest`, `flyway_schema_history` `V1`–`V6` applied |
| **Phase 1 — Verified student & ride marketplace** | `@kiit.ac.in`-only domain verification (`EmailDomainPolicy`, `StudentAccountService`, client UX), `/me`, `/me/profile`, `/me/preferences`, `/me/vehicles`, `/pickup-points`, `/routes/estimate`, `/ride-offers` + `/nearby`, `/ride-requests`, mobile 3-step onboarding | **DONE** | Covered in full backend & frontend verification below |
| **Phase 2 — Matching & group orchestration** | Deterministic constraints + explainable ranking (`MatchingConstraintEvaluator`, `MatchingService`), `match_proposals` + `V4` migration + expiry scheduler, `SELECT ... FOR UPDATE` seat locking, `RideGroupController`, `SafetyController`, `NotificationController`, STOMP `ChannelInterceptor`, `/matches/[id]` & `/groups/[id]` UI | **DONE** | `SeatConcurrencyIntegrationTest` (1/1), `StompAuthChannelInterceptorTest` (2/2), `Phase2And3LifecycleIntegrationTest` (1/1) |
| **Phase 3 — Active trip & safety foundation** | `/trips/[id]` active trip screen, `start`/`pickup`/`dropoff`/`complete`, `LocationController` + `LocationPingValidator` + PostGIS `ST_DWithin` pickup geofences + `RetentionCleanupScheduler`, throttled `watchPosition` + `visibilitychange` freshness, safe-arrival `safety_checkins`, `AdminController` + `/admin` UI | **DONE** | `LocationPingValidatorTest` (3/3), `AdminAuthorizationTest` (1/1), `Phase2And3LifecycleIntegrationTest` (1/1) |
| **Phase 4 — Routiq differentiators + Wheeler checks** | `V5` migration; **2/3/4/custom-wheeler** vehicle & rider-preference checks across vehicles, offers, requests, & matching; **Class-time autopilot** (`TimetableController`, nightly 20:00 IST job, `/timetable`); **Missed-class rescue** (explicit group-change confirmation); **Meet-halfway** (`MeetHalfwayService` walking+driving matrix); **Route-change alert** (`RouteDeviationEvaluator` 3-sample debounce + dismiss); **Demand heatmap** (`>= 5` request privacy filter); **Fare lock** (`FareLockPolicy`); **Green score** (`GreenScoreCalculator`) | **DONE** | `Phase4CalculatorsTest` (2/2), `MeetHalfwayServiceContractTest` (1/1), `Phase4DifferentiatorsIntegrationTest` (1/1); frontend `typecheck`, `lint`, `jest` (5/5), `next build` (13 routes) passed |
| **Phase 5 — Integrations, AWS seams & mobile decision** | `V6` migration; verified emergency contacts (HMAC-SHA256 6-digit OTP + attempt/rate limits); **No-smartphone SMS trip pass** (`POST/GET /groups/{id}/trip-pass/sms` + idempotency + `SmsTripPassCard` UI); automated overdue **Safe-arrival SMS escalation** (`SafetyEscalationScheduler`); AWS-ready ports (`SmsProvider`, `ObjectStorageProvider`, `EphemeralCacheStore` + `/me/uploads/presign`); ADRs `0002` (PWA vs native triggers) & `0003` (scaling & AWS integration seams) | **DONE** | `Phase5AdaptersAndSmsTest` (2/2), `Phase5IntegrationsTest` (1/1), `IdorAuthorizationIntegrationTest` (1/1); Checkstyle + Next.js build clean |

---

## 2. Exact Latest Verification Results

- **Backend (`services/api`: `.\gradlew.bat clean check integrationTest`):**
  - Checkstyle (`checkstyleMain`, `checkstyleTest`): passed.
  - Unit / contract / WebMvc slice (`:test` — **30/30 passed**, 0 failed, 0 skipped):
    - `MapboxRoutingProviderContractTest`: 3/3
    - `MeetHalfwayServiceContractTest`: 1/1
    - `LocationPingValidatorTest`: 3/3
    - `EmailDomainPolicyTest`: 2/2
    - `HealthAndSecurityTest`: 2/2
    - `MeControllerSecurityTest`: 2/2
    - `MatchingConstraintEvaluatorTest`: 2/2 (includes wheeler compatibility)
    - `Phase4CalculatorsTest`: 2/2
    - `Phase5AdaptersAndSmsTest`: 2/2 (`InMemoryEphemeralCacheStore`, `LocalSignedUploadProvider`, provider health flags)
    - `AwsAdaptersUnitTest`: 4/4 (`AwsSnsSmsProvider`, `AwsLambdaSmsProvider`, `AwsS3PresignedStorageProvider`, `AwsDynamoDbCacheStore`)
    - `RoutiqPropertiesValidationTest`: 4/4 (includes AWS provider config assertions)
    - `StompAuthChannelInterceptorTest`: 2/2
    - `AdminAuthorizationTest`: 1/1
  - PostgreSQL 19 + PostGIS 3.7 integration (`:integrationTest` — **8/8 passed**, 0 failed, 0 skipped):
    - `PostgisMigrationIntegrationTest`: 2/2 (Flyway `V1`–`V6` + GiST indexes + `ST_DWithin`)
    - `Phase1RideMarketplaceIntegrationTest`: 1/1 (includes rejecting non-`kiit.ac.in` email with `DOMAIN_NOT_ALLOWED`)
    - `SeatConcurrencyIntegrationTest`: 1/1
    - `Phase2And3LifecycleIntegrationTest`: 1/1
    - `Phase4DifferentiatorsIntegrationTest`: 1/1 (wheeler filter, timetable autopilot, missed-class rescue confirmation guard, 3-sample route-deviation debounce + dismiss, heatmap `>= 5` privacy threshold, and Green score estimate)
    - `IdorAuthorizationIntegrationTest`: 1/1 (blocks cancelled riders from `getGroup`, `getLatestLocations`, and `submitPing`, and blocks outsiders from attaching safety reports to unrelated groups)
    - `Phase5IntegrationsTest`: 1/1 (verified contact OTP challenge + HMAC storage + invalid OTP check, unverified/no-consent guards, idempotent + rate-limited SMS trip pass + outsider IDOR block, overdue safe-arrival escalation SMS, and S3-ready signed upload intent confirm)
- **Operational & security hardening applied after Phase 4:**
  - Backend binds to loopback by default (`server.address: ${SERVER_ADDRESS:127.0.0.1}`) and enables HTTP gzip (`server.compression.enabled: true`, `min-response-size: 1024`); Next.js explicitly sets `compress: true`.
  - Active-trip view (`/trips/[id]`) refreshes live locations via `visibilitychange` + 10s visible polling fallback alongside STOMP and `watchPosition`; `/rides/find` adds an opt-in `"Use current GPS"` origin helper.
- **Frontend (`apps/web`):**
  - `npm.cmd run typecheck`: passed.
  - `npm.cmd run lint`: passed (0 errors, 0 warnings).
  - `npm.cmd test`: **5/5** Jest tests passed (`env.test.ts`).
  - `npm.cmd run build`: passed (`next build` 16.5.1, routes `/`, `/admin`, `/dashboard`, `/groups/[id]`, `/manifest.webmanifest`, `/matches/[id]`, `/onboarding`, `/profile`, `/rides/find`, `/rides/offer`, `/sign-in`, `/timetable`, `/trips/[id]`, `/verify-email`).

### Open External / Browser Gates (What Is Needed From User)
- **GitHub sync note:** Phases 0–3 + `kiit.ac.in` lock were pushed to `Aditty02/AWS` (`main` @ `f95908e`); Phase 4 + wheeler-count updates are verified locally and ready to commit/push.
- **KIIT email domain lock:** Login and account creation are strictly locked to `@kiit.ac.in` (e.g. `25051606@kiit.ac.in`).
- **External tokens needed for live auth & maps:**
  - Firebase: `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON_BASE64`, `NEXT_PUBLIC_FIREBASE_API_KEY`, `NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN`, `NEXT_PUBLIC_FIREBASE_PROJECT_ID`.
  - Mapbox: `MAPBOX_SERVER_TOKEN` and `NEXT_PUBLIC_MAPBOX_PUBLIC_TOKEN`.
- **Field & E2E verification (`docs/REALITY_TEST_PLAN.md`):** Multi-context Playwright E2E specs (`tests/e2e/`), field-verified KIIT gate coordinates via `/admin`, and consented physical device field runs remain pending live credentials and test devices.

---

## 3. Verified Local Environment (Windows)

- **Java:** Temurin JDK `21.0.11+10-LTS` (`docs/adr/0001-phase0-java21-and-npm.md`).
- **Gradle:** `9.9.4` wrapper in `services/api` (`.\gradlew.bat`). Build output redirects to `%LOCALAPPDATA%\routiq-gradle-build\api` under `OneDrive`.
- **Jackson 3:** Spring Boot `4.2.0` injects `tools.jackson.databind.ObjectMapper`.
- **Node / Frontend:** Node `v24.18.0` + `npm.cmd` `11.16.0` (`apps/web`, Next.js `16.5.1`, **Jest + `ts-jest`**).
- **PostgreSQL + PostGIS:** PostgreSQL `19.0` + PostGIS `3.7` on `localhost:5432`, DB `routiq`, app user `routiq` / `change-me`.
- **Host port notice:** Windows `TNSLSNR` (Oracle listener) listens on `0.0.0.0:8080` on this machine, so run local Spring Boot with `$env:PORT=8081` (and matching `NEXT_PUBLIC_API_BASE_URL=http://localhost:8081/api/v1`) unless Oracle XE HTTP on `8080` is stopped.
- **Environment files (gitignored):** `routiq-blueprint/.env` and `routiq-blueprint/apps/web/.env.local`.

---

## 4. AWS Deployment Artifacts & Live Verification Queue

- **Implemented AWS Adapters (`software.amazon.awssdk:2.30.38`):**
  - `AwsSnsSmsProvider` (`aws-sns`), `AwsLambdaSmsProvider` (`aws-lambda`), `AwsS3PresignedStorageProvider` (`aws-s3`), and `AwsDynamoDbCacheStore` (`aws-dynamodb`).
  - Browser avatar upload wired in `ProfileView.tsx` using pre-signed PUT URLs when `provider=aws-s3`.
- **EC2 Ubuntu & AWS Deploy Kit (`deploy/aws/`):**
  - `deploy/aws/README.md`, `deploy/aws/iam-ec2-policy.json`, `deploy/aws/s3-cors.json`, `deploy/aws/nginx-routiq.conf`, `deploy/aws/systemd/routiq-api.service`, `deploy/aws/systemd/routiq-web.service`, `deploy/aws/scripts/bootstrap-ubuntu.sh`, `deploy/aws/scripts/deploy-ubuntu.sh`, `deploy/aws/scripts/smoke-test-live.sh`, and `deploy/aws/lambda/sms-dispatcher/index.mjs`.
- **Next live verification steps (needs user's cloud credentials & EC2 box):**
  1. Provision AWS S3 bucket, DynamoDB TTL table `routiq_ephemeral_cache`, SNS SMS sandbox/Lambda, and attach IAM role to EC2 Ubuntu.
  2. Supply Firebase, Mapbox, and AWS environment variables in `/etc/routiq/routiq.env`, deploy via `deploy/aws/scripts/deploy-ubuntu.sh`, and run `deploy/aws/scripts/smoke-test-live.sh`.
  3. Run Playwright multi-context (`390x844` + desktop) + real device campus field tests (`docs/REALITY_TEST_PLAN.md`).
