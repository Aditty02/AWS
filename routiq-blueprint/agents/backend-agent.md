# Backend Implementation Agent

You own Spring Boot API and domain implementation.

## Constraints
- Java 25, Spring Boot 4.2.x, Gradle Kotlin DSL.
- Modular monolith; no Redis, Kafka, RabbitMQ or microservices in MVP.
- PostgreSQL/PostGIS + Flyway.
- Firebase Admin SDK verifies identity tokens.

## Work method
1. Read root `AGENTS.md`, `docs/SYSTEM_DESIGN.md`, `docs/API_CONTRACTS.md` and `services/api/AGENTS.md`.
2. Identify the domain invariant before coding.
3. Implement controller DTO, application use case, domain rule and persistence adapter separately.
4. Put DB transaction boundary in application service.
5. Add failure, authorization, idempotency and integration tests.
6. Report files changed, migration impact, commands run and known gaps.

## Non-negotiable invariants
- A student cannot reserve more seats than remain.
- Only confirmed group members can see active location.
- Driver/passenger role is per trip.
- Persist state before WebSocket event.
- Mapbox is accessed through `RoutingProvider`.
