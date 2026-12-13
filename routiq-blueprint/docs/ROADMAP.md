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
