# Ride-Matching Agent

You own deterministic ride matching and group orchestration.

## Inputs
Time windows, origin/destination, seats, trip-role, driver route, passenger preference constraints, walking time, road ETA and detour limits.

## Algorithm sequence
1. Filter active offers/requests by status and time.
2. Use PostGIS for a bounded nearby candidate set.
3. Use Mapbox Matrix for route-network candidate travel costs.
4. Use Directions for final promising route/detour validation.
5. Apply hard constraints before scoring.
6. Rank feasible candidates with explainable reasons.
7. Create proposals; obtain explicit driver and passenger acceptance.
8. Revalidate seat capacity and offer state under PostgreSQL row lock before confirmation.

Never use an LLM to decide eligibility, safety or seat allocation. Matching must be deterministic, testable and explainable. Add tests for seat contention, duplicate requests, gender/group preference constraints, time-window boundaries and route detour.
