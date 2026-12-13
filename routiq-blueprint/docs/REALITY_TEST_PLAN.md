# Routiq Reality Testing and Navigation Validation Plan

## 1. Testing principle
A route that looks plausible on a map screenshot is not proof that it is navigable. Routiq must validate actual road/path routing, pickup accessibility, location quality, route deviations and multi-user state using both deterministic tests and controlled field runs.

## 2. Test layers

### A. Unit tests (fast, every change)
- Match constraints: time windows, seat count, preferences, max walk/detour.
- State machines: valid and invalid offer/proposal/group/member transitions.
- Fare cap: group changes, participant dropouts and explicit re-acceptance.
- Geofence math and freshness rules.
- Route-deviation debounce using a synthetic trace.
- Green-score formula using explicit assumptions.

### B. Database integration tests
- Run migrations against PostgreSQL with PostGIS enabled.
- Verify GiST indexes and SRIDs.
- Test `ST_DWithin` candidate queries at just-inside and just-outside boundaries.
- Test `SELECT ... FOR UPDATE` under concurrent requests.
- Launch two concurrent attempts for the final seat; exactly one must succeed.
- Verify idempotent retries do not create duplicate memberships or notifications.
- Test expired location-ping cleanup.

### C. Provider contract tests
- Use WireMock or recorded sanitized fixtures for Mapbox Directions, Matrix and Map Matching responses.
- Test no-route, partial-route, provider timeout, rate-limit and malformed-response behavior.
- Test retries only for idempotent reads; never retry a user-facing state transition blindly.
- Keep a separate small staging smoke suite that calls real Mapbox APIs. Do not call paid/provider APIs on every unit-test run.

### D. Browser E2E tests
Use Playwright with two or more independent browser contexts:
- Student A offers a ride.
- Student B and C request seats.
- Driver accepts; passengers accept.
- All clients see the same confirmed group and route.
- One participant cancels; seats and fare cap recalculate according to policy.
- A full group rejects an additional passenger.
- A non-member cannot subscribe to a group's WebSocket stream or read its location.
- Reload/reconnect; client recovers from REST and does not depend on missed WebSocket events.

### E. Real-world field tests
Run only with informed, consenting student testers and a safety plan. Do not use real participant data in public demos.

1. Manually verify a small list of public campus pickup points and their coordinates.
2. Select repeatable routes from campus pickup points to destinations chosen by the test team (for example, a public transit hub or another public landmark). Record the chosen route, departure time, Mapbox profile and weather/traffic context.
3. Have a consenting tester follow the displayed route using the web app in the foreground.
4. Record anonymized GPS traces at a suitable sampling interval, accuracy and timestamp; remove direct identifiers.
5. Compare planned route geometry with observed trace, but do not expect GPS points to lie exactly on the road centreline.
6. Repeat at different times and on different devices/network conditions.
7. Test pickup accessibility on foot. A route is not acceptable merely because the coordinate is close in a straight line.
8. Test a deliberate safe deviation (where permitted), a GPS outage, low accuracy, app tab backgrounding, screen lock and network reconnect.

## 3. Acceptance criteria (initial targets; tune after baseline)
- No ride group can reserve more passengers than vehicle capacity, even under concurrent requests.
- No unverified account can create/accept rides.
- No non-member can access trip location or private group data.
- Displayed road distance/ETA comes from a routing provider response, not straight-line distance.
- Every confirmed trip has a stored route snapshot and explicit participant acceptances.
- A single noisy GPS sample never creates a route-deviation alert.
- A route deviation is alerted only after the configured consecutive-sample rule is satisfied.
- If the browser suspends location sharing, the UI clearly shows stale/offline status rather than displaying a falsely live marker.
- A WebSocket reconnect restores the correct state using REST.
- Every tested campus pickup point is physically accessible to the intended user type during its stated hours.

## 4. Required GIS scenarios
- One-way road: reverse-direction ETA differs where the road network requires it.
- Road barrier/wall: nearby points on opposite sides must not be considered walkable just because the straight-line distance is small.
- Parallel roads: GPS on a parallel road should not cause a false route-deviation alert without repeated evidence.
- GPS drift: low accuracy must reduce confidence and suppress alerts.
- Detour: adding a passenger must produce a measurable road-network detour.
- No route: matching candidate is rejected or shown as unavailable, not assigned a fabricated ETA.
- Pickup point outside access hours: candidate is excluded.
- Traffic profile failure: fall back only if product policy permits, and clearly label the ETA source.

## 5. Reality-test record template

For every route test, store:
- Test ID and date/time.
- Origin/destination test fixture IDs (not a tester's home address).
- Device/browser/OS and permission state.
- Mapbox profile and request timestamp.
- Planned distance and duration.
- Observed travel duration and anonymized trace reference.
- GPS accuracy distribution and any missing samples.
- Pickup/dropoff accessibility result.
- Route issues, false alerts and network interruptions.
- Tester consent reference and data deletion date.

## 6. Release gate
Do not launch a feature called live route monitoring until foreground/background behavior has been tested honestly. Do not release route-change alerts or Safe-arrival escalation as a substitute for emergency services. Publish a clear limitation and support contact.
