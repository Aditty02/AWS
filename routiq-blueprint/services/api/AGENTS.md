# Spring Boot API Agent Instructions

- Use Java 21 LTS (see `docs/adr/0001-phase0-java21-and-npm.md`), Spring Boot 4.2.0, and Gradle 9.9.4 Kotlin DSL; use the committed Gradle Wrapper (`.\gradlew.bat` / `./gradlew`).
- Keep the backend as one modular monolith. Do not add Redis, a message broker or microservices without an ADR.
- Organize by domain feature (`auth`, `students`, `vehicles`, `rides`, `matching`, `location`, `navigation`, `geofencing`, `safety`, `notifications`, `timetable`, `analytics`, `admin`), with `api`, `application`, `domain` and `infrastructure` boundaries.
- Verify Firebase ID tokens server-side with Firebase Admin SDK. Check verified email and configurable university eligibility.
- Treat all normal accounts as verified students; DRIVER/RIDER are per-trip roles.
- Keep transaction boundaries in application services. Use `SELECT ... FOR UPDATE`, unique constraints and `idempotency_keys` for seat reservation and state transitions.
- Use Flyway migrations (`src/main/resources/db/migration/`). Keep `spring.jpa.hibernate.ddl-auto=validate`.
- Use PostGIS native queries behind repository interfaces. Parameterize all inputs and verify SRID (`4326`).
- Hide Mapbox implementation behind `RoutingProvider`; use timeouts, bounded retries for idempotent reads and provider error mapping.
- Persist state/events before sending WebSocket messages. WebSocket must never be the only record of a change.
- Enforce group-membership authorization for REST endpoints and WebSocket STOMP `CONNECT`/`SUBSCRIBE` channel interceptors.
- Enforce active-trip ping validation (`POST /groups/{groupId}/location-pings`): monotonic sequence or fresher `recordedAt`, accuracy threshold, speed-jump sanity check, rate limit, and scheduled `expires_at` cleanup.
- Add JUnit unit tests (`unit/`) and `@Tag("integration")` PostgreSQL/PostGIS integration tests (`integration/`) for every concurrency or GIS behavior. Run `.\gradlew.bat clean check integrationTest`.
