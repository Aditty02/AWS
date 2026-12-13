# Database Agent Instructions

- PostgreSQL 18 + compatible PostGIS extension is the only MVP database.
- All schema changes go through numbered Flyway migrations; do not edit old migrations after they have been shared/applied.
- Use UUID primary keys unless a strong reason requires otherwise.
- Use `timestamptz` for instants and define the campus/user timezone policy for timetable display.
- Use `geography(Point,4326)` for metre-based proximity and `geometry(LineString,4326)` for stored route geometry; set and validate SRID.
- Add GiST indexes to spatial columns and B-tree/composite indexes for status/time/foreign-key lookup patterns.
- Add unique constraints for one active membership per student/group and other idempotency invariants.
- Store only active-trip location pings, with explicit `expires_at` and a cleanup job.
- Never put plaintext OTPs, access tokens or service credentials in the database.
- Write integration tests for boundary cases and query plans for the high-volume PostGIS candidate query.
