# Routiq GIS, Geofencing and Real Navigation Design

## 1. Separate the jobs

- **Mapbox GL JS:** render the map, route line, pickup markers, group markers and user-selected map points in the browser.
- **Mapbox Directions API:** calculate an actual route on the road/path network; return route geometry, distance, duration, legs and steps.
- **Mapbox Matrix API:** efficiently compare road-network travel times/distances for multiple candidate pickup/dropoff points.
- **Mapbox Map Matching API:** snap noisy GPS traces to likely road/path geometry for route analysis. It is not the primary navigation route engine.
- **PostGIS:** find nearby offers, requests, pickup points and geofence candidates using indexed spatial queries.

Do not calculate a route by drawing a straight line between two coordinates. Straight-line distance may be used only as a cheap first-stage filter, never as the displayed road distance, ETA, fare basis or detour proof.

## 2. Spatial data conventions
- Store points as `geography(Point,4326)` when distance thresholds are in metres.
- Store route lines as `geometry(LineString,4326)` with SRID explicitly set.
- Add GiST indexes to spatial columns.
- Use `ST_DWithin(origin_geog, query_geog, radius_m)` for nearby candidate filtering; PostGIS documents that this predicate can use available spatial indexes.
- Use `ST_Intersects`, `ST_Covers` or `ST_Within` for configured polygon/geofence logic, after verifying coordinate order and SRID.
- Coordinates sent to Mapbox are longitude,latitude. Be explicit: GeoJSON coordinates are `[longitude, latitude]`.

Example candidate filter (illustrative SQL; adapt aliases/types to the migration):

```sql
SELECT id, driver_student_id
FROM ride_offers
WHERE status = 'PUBLISHED'
  AND departure_window && tstzrange(:from_time, :to_time, '[]')
  AND ST_DWithin(origin_geog, :search_point::geography, :pickup_radius_m)
ORDER BY lower(departure_window)
LIMIT 100;
```

This finds candidates near the origin only. It does not prove a road-compatible match. Continue with route ETA/detour evaluation.

## 3. Matching pipeline with real road costs

1. **Coarse database filter:** active offers/requests, time overlap, nearby pickup using PostGIS.
2. **Candidate cap:** retain a bounded set; do not send every student coordinate to a provider.
3. **Road-network matrix:** use Mapbox Matrix to estimate candidate pickup travel times and relevant destination relations. Respect the provider's coordinate/element limits and current pricing.
4. **Full route checks:** call Directions for promising candidates, using the actual driver route and candidate stops/waypoints. Calculate added distance/time and return geometry/steps.
5. **Pickup selection:** compare approved pickup points using walking and driving routes. A geometric midpoint is not necessarily reachable or safe.
6. **Compatibility constraints:** time window, seat count, user preferences, max walk, max detour and maximum stop count.
7. **Explainable ranking:** persist the route-estimate snapshot and human-readable reason for the proposal.
8. **Revalidate on acceptance:** route, seats, offer status and time may have changed. Recalculate or validate a fresh-enough snapshot before confirming.

Cache only where allowed by Mapbox terms and the product's freshness requirements. Store only necessary route summaries/geometry and record provider, profile, timestamp and version/fingerprint. Review provider licensing and retention rules before persisting or redistributing provider data.

## 4. Real navigation vs route display

For MVP, Routiq provides route guidance on the web map, not a promise of a fully featured native turn-by-turn navigation engine:
- Draw Directions route geometry.
- Display next-step text from returned route steps where available.
- Show current user position and distance to pickup/destination.
- Allow external navigation handoff as an optional fallback.
- Record live location only after the student explicitly starts/shares an active trip.

Browser geolocation requires a secure context (HTTPS) and user permission. A PWA/browser may throttle or suspend work when backgrounded or the device is locked. Therefore:
- Do not advertise guaranteed background GPS tracking or guaranteed off-route alerts in the web MVP.
- Explain that live sharing works best while the trip screen remains active.
- If robust background tracking becomes a hard requirement, build a native Android app with background-location permission and platform-specific lifecycle handling.

## 5. Location ping contract

Suggested starting behavior (tune from field tests):
- Send a ping every 5–10 seconds while the trip screen is active, or after meaningful movement (for example 15–25 metres), whichever comes first.
- Include `latitude`, `longitude`, `accuracyMeters`, `recordedAt`, `sequenceNumber` and active `groupId`.
- Server checks token, group membership, active trip state, timestamp freshness, plausible speed/jump and accuracy threshold.
- Reject or mark low-quality points; do not trigger safety alerts from one noisy sample.
- Broadcast only to confirmed group members.
- Keep short-lived pings with an expiry time; aggregate/retain only what a documented safety or dispute policy requires.
- Stop sharing immediately on trip completion, cancellation or user opt-out.

## 6. Route deviation logic

- Compare a sequence of GPS samples against the planned route, not one sample against one line.
- Consider GPS accuracy, road-parallel geometry and expected route progress.
- Optionally map-match a cleaned trace; Mapbox recommends roughly five-second sampling for suitable map-matching traces and documents a 100-coordinate request limit.
- Trigger a review/alert only after a configurable number of consecutive good-quality samples exceed the corridor threshold and the vehicle is not plausibly stopped/re-routing.
- Re-run Directions if the user explicitly chooses Re-route or if the system supports automatic re-routing.
- Notify trip members with neutral wording: “The current location appears to differ from the planned route. Check the route.” Avoid implying wrongdoing.
- Record the decision basis and let a user dismiss false positives.

## 7. Geofences and pickup safety

- Begin with admin-curated campus gates and public pickup points, each with verified coordinates, name, access notes and active status.
- Use PostGIS to detect whether a fresh ping is within the configured radius/polygon.
- Geofence radius is a configurable parameter, not a universal constant. Test GPS drift at each pickup point.
- A pickup point must be public, accessible and approved by the operator; do not automatically suggest an isolated road shoulder or private property.
- For Meet-halfway, score candidates by pedestrian route, driver detour, public accessibility and operating hours. Do not use geometric midpoint alone.

## 8. Mapbox integration boundary

Create a backend interface such as:

```java
public interface RoutingProvider {
    RouteResult getRoute(RouteRequest request);
    TravelMatrix getMatrix(MatrixRequest request);
    MatchedTrace matchTrace(TraceRequest request);
}
```

Mapbox implementation sits in `modules/navigation/infrastructure/mapbox`. Controllers and matching domain code must not construct raw Mapbox URLs. Use typed requests/responses, timeouts, retries only for safe idempotent reads, bounded concurrency, request correlation IDs and provider error mapping.

Use two token classes:
- Public, URL-restricted browser token for Mapbox GL JS.
- Secret server token for server-side Directions/Matrix/Matching calls, kept out of frontend bundles.

## 9. GIS test dataset

Create a non-production seed fixture containing:
- KIIT campus gates/approved pickup points, after manually validating coordinates.
- Nearby public points chosen by the team for field testing.
- Synthetic students and ride offers with deterministic coordinates.
- Known one-way-road and detour cases.
- GPS replay traces collected with tester consent.

Never invent coordinates and label them as verified. Put `source`, `verified_by`, `verified_at` and notes on curated campus points.
