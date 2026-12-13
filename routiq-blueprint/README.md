# Routiq — Shared-Ride Platform Blueprint & Phase 0 Foundation

Routiq is a KIIT-focused, student-verified shared-ride platform. This repository contains the product scope, system design, GIS/navigation rules, reality-testing plan, security guidance, proposed API contract, AI coding-agent instructions, and Phase 0 backend/frontend/database foundation.

## Decisions

- **Web first:** Next.js App Router + TypeScript as a responsive Progressive Web App (PWA), managed with `npm`.
- **Backend:** Java 21 LTS (see `docs/adr/0001-phase0-java21-and-npm.md`) + Spring Boot 4.2.0, built with Gradle Kotlin DSL and the committed Gradle 9.9.4 Wrapper.
- **Database:** PostgreSQL + PostGIS + Flyway migrations.
- **Authentication:** Firebase Authentication, with server-side ID-token verification using Firebase Admin SDK.
- **Maps:** Mapbox GL JS in the browser; Mapbox Directions, Matrix and (where useful) Map Matching APIs behind the backend `RoutingProvider`.
- **Realtime:** Spring WebSocket/STOMP on one backend instance.
- **No Redis in the MVP.** PostgreSQL is the durable source of truth. Do not add Redis, Kafka, RabbitMQ or microservices without an approved architecture decision.

## Local development prerequisites

- JDK 21 LTS (Temurin 21 or compatible).
- Committed Gradle Wrapper in `services/api` (`./gradlew` / `.\gradlew.bat`); no global Gradle install required.
- Node.js 24 LTS + `npm`.
- PostgreSQL with the **PostGIS** extension enabled (or Docker with `compose.yaml`).
- Firebase project and Mapbox access tokens for integration testing.
- Redis is not required.

## Quick start (Phase 0)

1. Copy `.env.example` values into your shell or local `.env` files (never commit secrets).
2. Provision PostgreSQL with PostGIS (e.g., `docker compose up -d` or local PostgreSQL with PostGIS installed), create database `routiq` and user `routiq`, and enable PostGIS.
3. Run backend checks & unit tests:
   - Windows PowerShell: `cd services/api; .\gradlew.bat clean check`
   - macOS/Linux: `cd services/api && ./gradlew clean check`
4. Run PostGIS migration integration test (requires PostgreSQL + PostGIS running):
   - Windows PowerShell: `cd services/api; .\gradlew.bat integrationTest`
   - Optional dev seed SQL: `database/seeds/01_dev_seed.sql` (synthetic unverified placeholder data).
5. Install frontend dependencies and run checks:
   - `cd apps/web`
   - `npm install` (or `npm ci`)
   - `npm run typecheck`
   - `npm run lint`
   - `npm test`
   - `npm run build`

## Read in this order

1. `docs/PRODUCT_SPEC.md` — roles, user journeys and feature scope.
2. `docs/SYSTEM_DESIGN.md` — components, state machines, data model and repository structure.
3. `docs/GIS_AND_NAVIGATION.md` — geospatial query and actual-road navigation requirements.
4. `docs/MOBILE_AND_PING_ARCHITECTURE.md` — mobile-first screen inventory, 3-step onboarding, architecture audit, and active-trip ping rules.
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

## Status

Phase 0 foundation is scaffolded (`services/api`, `apps/web`, Flyway migrations, synthetic seeds, and CI). Implement Phases 1–5 incrementally per `docs/ROADMAP.md`.
