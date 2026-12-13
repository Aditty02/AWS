# Routiq — Repository-wide Agent Instructions

## Mission
Build Routiq as a reliable, student-verified, KIIT-focused, **mobile-first** shared-ride PWA. Prefer correct state transitions, trustworthy road routing, privacy, mobile usability, and testability over premature optimization.

## Locked architecture decisions
- Frontend: Next.js App Router + TypeScript, **mobile-first responsive PWA** (`360px–430px` primary viewport) managed with `npm` (`package-lock.json`).
- Backend: Java 21 LTS (per `docs/adr/0001-phase0-java21-and-npm.md`) + Spring Boot 4.2.0 + Gradle 9.9.4 Kotlin DSL (`services/api` wrapper).
- Database: PostgreSQL + PostGIS + Flyway migrations. Never rely on Hibernate schema auto-update outside disposable local experiments.
- Identity: Firebase Authentication; backend verifies every Firebase ID token using Firebase Admin SDK.
- Mapping: Mapbox GL JS in the browser. Use backend adapters for Directions, Matrix and Map Matching API calls.
- Realtime: Spring WebSocket/STOMP; single backend instance for MVP.
- No Redis, Kafka, RabbitMQ or microservices in MVP. PostgreSQL is the source of truth.
- Local config: `routiq-blueprint/.env` and `apps/web/.env.local` (gitignored) hold local database/dev settings; never commit secrets.

## Domain language
A Student owns an account. A Student may act as DRIVER (offer a vehicle) or RIDER (request a seat) per trip. Do not create separate `STUDENT` and `RIDER` account identities. ADMIN is a separate privileged authorization role.

## Engineering rules
1. Use feature-first modular monolith packages: `auth`, `students`, `vehicles`, `rides`, `matching`, `location`, `navigation`, `geofencing`, `safety`, `notifications`, `timetable`, `analytics`, `admin`.
2. Within a backend feature, separate `api`, `application`, `domain`, and `infrastructure` concerns where useful.
3. Controllers validate transport input and delegate. Do not put business rules in controllers or JPA entities.
4. Use request/response DTOs. Never serialize persistence entities directly.
5. Put transaction boundaries in application services. Use PostgreSQL row locks/constraints (`SELECT ... FOR UPDATE`) to prevent double booking.
6. Every state-changing endpoint must be authorized, validated, auditable where safety-relevant, and idempotent (`Idempotency-Key`) where retries are possible.
7. Persist the authoritative ride state before emitting a WebSocket message. WebSocket is a notification channel, not the source of truth. Clients must recover by fetching REST state after reconnect or sequence gaps.
8. Use PostGIS for spatial candidate filtering. Never use straight-line distance as a substitute for road-network distance or ETA.
9. Route calculations must pass through a `RoutingProvider` interface. Keep Mapbox-specific code in an infrastructure adapter and test it with recorded fixtures/WireMock.
10. Do not trust client-provided fare, user role, student verification, seat count, route duration or matched status. Recalculate/validate on the server.
11. Keep location sharing off by default and active only during an explicitly started trip. Store the minimum location history necessary and expire it via scheduled cleanup.
12. Never expose emergency contacts, private email, gender preference, exact home address or raw location to unrelated users.
13. Never claim the PWA can guarantee background location tracking. Location monitoring is best-effort while the web app is active; follow `docs/MOBILE_AND_PING_ARCHITECTURE.md` for `watchPosition` throttling, freshness states, and route-deviation debouncing.
14. Design student flows mobile-first (progressive 3-step onboarding, thumb-zone primary actions, minimal screens) per `docs/MOBILE_AND_PING_ARCHITECTURE.md`.
15. No hardcoded API keys, credentials, student domains, campus geofences or production coordinates. Use configuration and documented seed data.
16. Add or update tests with every behavior change. Run formatting/linting, unit tests, integration tests relevant to the change, and frontend type/lint checks.

## Required quality gates
- Backend: `.\gradlew.bat clean check` (Checkstyle + unit/slice tests) and `.\gradlew.bat integrationTest` (PostgreSQL + PostGIS migrations & spatial checks).
- Frontend: `npm.cmd run typecheck`, `npm.cmd run lint`, `npm.cmd test` (Jest + `ts-jest`), and `npm.cmd run build`. (Note: Jest is used over Rollup-based Vitest on Windows due to native `.node` Application Control blocks.)
- Database: migrations apply from an empty PostGIS-enabled database; spatial indexes are present.
- E2E: key student journeys pass in Playwright at both mobile (`390x844`) and desktop viewports.
- GIS: route tests use actual road-network directions/fixtures; do not assert using straight-line geometry.
- Security: negative tests prove one student cannot read or update another student's private trip/location data.

## Change discipline
- Always read `HANDOFF.md` first to see current phase progress, verified test commands, and open items, and update `HANDOFF.md` before ending a session or switching phases.
- Read the relevant docs and nested `AGENTS.md` before editing.
- Keep changes scoped; do not silently change locked technology decisions.
- For a new dependency, explain why the standard library/current stack is insufficient.
- For a new service, broker, database or external provider, propose an ADR first.
- Report what changed, tests run, failures, and known limitations. Do not claim a test passed unless it was actually run.
