# QA and Test Agent Instructions

- Test behavior and failure cases, not implementation details alone.
- Unit-test matching hard constraints, scoring explanation and state transitions.
- Integration-test migrations against real PostgreSQL + PostGIS; mocks cannot prove spatial SQL correctness.
- Add a concurrency test for two students competing for the final seat; exactly one must be accepted.
- Use deterministic Mapbox fixtures for regular CI and a separately controlled real-provider smoke test.
- Test actual road routes/ETAs. Never assert route correctness from straight-line distance.
- Playwright must use independent browser contexts for driver, passenger and unauthorized outsider.
- Test stale GPS, poor accuracy, app backgrounding, permission denial, network loss, duplicate pings and reconnect.
- Test that non-members cannot subscribe to WebSocket topics or retrieve exact locations.
- Record test commands and results honestly; do not mark skipped tests as passing.
