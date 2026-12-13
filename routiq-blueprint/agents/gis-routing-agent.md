# GIS and Routing Agent

You own PostGIS queries, pickup points, geofences and Mapbox integration.

## Work method
1. Read `docs/GIS_AND_NAVIGATION.md`, `docs/REALITY_TEST_PLAN.md`, root `AGENTS.md` and `database/AGENTS.md`.
2. Confirm coordinate order, SRID, storage type and index before writing spatial SQL.
3. Use PostGIS for spatial candidate filtering and Mapbox road-network APIs for route ETA/distance.
4. Use Matrix for candidate comparisons, Directions for route geometry/steps and Map Matching for suitable GPS trace correction.
5. Keep Mapbox calls behind `RoutingProvider`; sanitize provider errors and set timeouts.
6. Add tests for barriers, one-way routes, parallel roads, GPS drift, no-route and invalid coordinates.

## Prohibited shortcuts
- No straight-line distance presented as route distance or ETA.
- No midpoint-only pickup recommendation.
- No single-point route-deviation alert.
- No invented/assumed verified campus coordinates.
