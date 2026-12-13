# ADR 0003: Phase 5 Scaling Boundary & AWS Integration Adapter Seams

- **Status:** Accepted
- **Date:** 2026-12-13
- **Phase:** Phase 5 (Integrations and AWS readiness)

## Context
Routiq runs as a single-instance Spring Boot 4.2 modular monolith + Next.js web app backed by PostgreSQL + PostGIS (`SELECT ... FOR UPDATE` seat locks, spatial matching, and geofencing). For hackathon and AWS EC2 Ubuntu hosting, the platform must support plugging in **at least two AWS managed services** (e.g. Amazon SNS / AWS Lambda + SQS, Amazon S3, Amazon DynamoDB TTL, or Amazon ElastiCache) cleanly after Phase 5 without rewriting core domain services or compromising PostGIS/ACID guarantees.

## Decision
1. **Single authoritative DB & single-instance default:** PostgreSQL + PostGIS remains the sole system of record for rides, seats, matching, geofences, and safety workflows. The in-memory Spring STOMP broker remains active while running 1 backend instance (`127.0.0.1:8080` behind Nginx TLS on EC2 Ubuntu).
2. **Explicit AWS-swappable infrastructure seams in Phase 5 (`routiq.integrations.*`):**
   - **SMS / Alerts (`SmsProvider`):** Application workflows call `SmsProvider` (`in.routiq.modules.notifications.domain.SmsProvider`). Default is `local` (`LocalAuditSmsProvider`); switching `routiq.integrations.sms.provider` to `aws-sns` or `aws-lambda` drops in Amazon SNS / SQS-Lambda dispatch with zero domain edits.
   - **Object Storage (`ObjectStorageProvider`):** Avatar and vehicle verification uploads flow through pre-signed upload intents (`ObjectStorageProvider`). Default is `local`; `aws-s3` plugs in S3 `PutObject` pre-signed URLs so media never touches EC2 local disk.
   - **Ephemeral Cache / Rate-Limit Store (`EphemeralCacheStore`):** SMS/OTP rate limits and `>= 5` anonymized demand heatmap caches read/write via TTL-scoped `EphemeralCacheStore`. Default is `local` (in-memory concurrent TTL map); `aws-dynamodb` (DynamoDB TTL table) or `redis` drops in seamlessly.
3. **Multi-instance WebSocket scaling gate:** Do not add a second backend replica until metrics require it, and enable an external STOMP relay / Redis (Amazon ElastiCache) pub-sub adapter under a follow-up deployment config rather than running split-brain in-memory brokers.

## Consequences
- All Phase 5 flows build, run, and pass PostgreSQL integration tests offline with zero external cloud dependencies.
- Post-Phase-5 AWS wiring on EC2 Ubuntu only adds AWS SDK v2 adapter beans (`@ConditionalOnProperty`) and environment variables, satisfying multi-service AWS deployment cleanly.
