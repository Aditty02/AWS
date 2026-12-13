# ADR 0001: Phase 0 Local Toolchain Alignment (Java 21 and npm)

- **Status:** Accepted
- **Date:** 2026-12-13

## Context
The Routiq blueprint originally proposed Java 25 and an unspecified Node package manager. On the target Windows development environment, Temurin JDK 21.0.11 LTS and Node.js 24 with `npm` 11.16.0 are installed, while `pnpm` and JDK 25 are not present.

Spring Boot 4.2.0 officially supports Java 17–27, and Gradle 9.9.4 supports Java 21 without requiring external toolchain downloads.

## Decision
1. Pin `services/api` to Java 21 (`JavaLanguageVersion.of(21)`) on Spring Boot 4.2.0 with the committed Gradle 9.9.4 Wrapper.
2. Use `npm` (`package-lock.json`) for `apps/web`.
3. Keep all other locked architecture decisions unchanged: Next.js App Router + TypeScript PWA, Spring Boot modular monolith, PostgreSQL + PostGIS + Flyway, Firebase Admin SDK verification, Mapbox behind `RoutingProvider`, single-instance Spring WebSocket, and no Redis/Kafka/microservices in the MVP.

## Consequences
- Backend and frontend builds and tests run cleanly out of the box on Java 21 and Node 24 / npm.
- Upgrading the Gradle toolchain target to Java 25 later only requires changing `JavaLanguageVersion.of(21)` once JDK 25 is installed in dev and CI.
