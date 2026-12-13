# Routiq Product Specification

## 1. Product definition
Routiq helps verified KIIT students coordinate shared trips. A student can publish a ride with available seats or request a seat on a compatible ride. Routiq finds candidates using location, road-network travel time, departure window, destination compatibility, available seats and user-selected preferences. All participants explicitly accept a proposed group before it becomes confirmed.

Routiq is not a public taxi marketplace in the MVP. Treat any cost amount as a transparent cost-sharing estimate/cap, not a guaranteed commercial fare, unless the product later obtains the legal, operational and payment arrangements needed for that claim.

## 2. Terms: student vs driver vs rider

| Term | Meaning | Account type? |
|---|---|---|
| Student | A KIIT-verified account owner | Yes — base identity |
| Driver / ride host | Student offering a vehicle and seats for a particular trip | No — trip role |
| Rider / passenger | Student seeking a seat on a particular trip | No — trip role |
| Admin | Authorized operator/moderator with restricted tools | Yes — privileged role |

The same student may offer a ride on Monday and request a ride on Tuesday. Use UI actions **Offer a ride** and **Find a ride** rather than asking the student to register as a permanent driver or passenger.

## 3. Identity and onboarding
1. Student enters their university email.
2. Client checks format for immediate feedback; backend independently checks an administrator-configured allowed-domain list.
3. Firebase completes email ownership verification.
4. Client sends the Firebase ID token to the backend.
5. Backend verifies the token with Firebase Admin SDK, checks verified email and allowed domain, and creates/loads the student account.
6. Student completes profile and accepts privacy, location-sharing and safety terms.
7. Optional stronger eligibility check: compare roll number/enrolment against a university-approved roster or a one-time admin-managed eligibility list.

**Important:** Firebase web passwordless email authentication is email-link sign-in. It is not a built-in six-digit numeric email OTP entry flow. If Routiq requires a six-digit code, implement a separate server-validated OTP service with a mail provider, hashed OTP storage, short expiry, attempt limits and resend throttling. Do not pretend email-link verification is a numeric OTP.

Do not hardcode the university email suffix until KIIT confirms the correct student email domains. Some students may use different official aliases. Store the allowlist in server configuration/admin settings.

## 4. Core user journeys

### A. Find a ride (passenger)
- Choose origin, destination and departure time/window.
- Select seat count and optional preferences.
- See candidate offers with route-aware pickup, ETA, detour, estimated cost share and driver/vehicle details that are safe to disclose.
- Request to join; wait for driver and group confirmation.
- See confirmed pickup point and route.
- During an active trip, opt in to live location sharing.
- Complete arrival check-in; report/block if needed.

### B. Offer a ride (driver)
- Select vehicle, available seats, origin, destination and departure time.
- Choose acceptable detour/time limits and pickup flexibility.
- Review candidate passenger requests.
- Accept/reject proposals; do not silently add passengers.
- Confirm the group and the cost-sharing cap before the trip.
- Start trip; share live location while active; mark pickups/drop-offs and complete trip.

### C. Multi-person group lifecycle
A group has one driver and one or more passenger members, subject to seat capacity. A match is only a proposal until required participants accept. Every acceptance/cancellation is persisted and emitted as a durable event. A group must never exceed confirmed seat capacity.

## 5. Feature catalogue and priority

### MVP — must ship
- KIIT email verification and student profile.
- Offer a ride / Find a ride flows.
- Vehicle details and seat capacity.
- Manual origin/destination selection with Mapbox search/map selection.
- Mapbox road directions and route display; show distance and estimated duration.
- Geospatial nearby candidate search using PostGIS.
- Rule-based match scoring using departure window, road ETA, route detour, pickup walk distance, destination compatibility, preferences and seats.
- Multi-user ride group with explicit accept/decline and safe state transitions.
- Live ride status and in-app updates over WebSocket.
- Active-trip location sharing with clear start/stop controls.
- Verified pickup-point list for initial campus gates/public meeting locations.
- Basic notification inbox; browser push as a progressive enhancement.
- Cancellation, no-show, report and block flows.
- Safe-arrival check after trip completion.
- Admin tools for student suspension, reports, allowed email domains, verified pickup points and basic trip moderation.
- Audit log for security/safety-sensitive actions.

### V1 — after the core loop is reliable
- **Class-time autopilot:** student enters weekly timetable; Routiq suggests matches for upcoming class-related journeys the previous evening. Timetable is user-entered initially; no unsupported promise of university-system integration.
- **Missed-class rescue:** student marks a cancellation/delay or changes their departure; system re-runs matching and requests participant confirmation before changing a confirmed group.
- **Meet-halfway pickup:** suggest only approved/public pickup points. Compare pedestrian access and driver detour using road-network directions, not geographic midpoint alone.
- **Route-change alert:** compare active GPS trace to planned route; alert only after multiple reliable off-route samples. PWA monitoring is best-effort while foreground/active.
- **Demand heatmap:** aggregate route/time demand into coarse cells and time buckets; hide sparse cells (initial privacy rule: show only buckets meeting a minimum group count, e.g. 5 requests).
- **Fare lock:** show a maximum student contribution before acceptance. Lock the cap only when the cost-sharing policy specifies who absorbs a shortfall if members leave; any changed cap requires explicit re-acceptance.
- **Green score:** estimate shared kilometres and avoided solo travel using a documented vehicle/emission-factor assumption. Label it as an estimate, not measured carbon savings.

### V2 — operational integrations
- **No-smartphone trip pass:** SMS trip summary to a nominated contact with explicit consent. Requires an SMS provider, delivery-status handling, rate limits and a contact verification step.
- More reliable background tracking and push notifications through native Android/iOS apps if user testing shows PWA limitations are unacceptable.
- Optional university roster or timetable integration after written permission and API access.
- Payments only after legal/compliance review and a separate product decision.

## 6. Preferences and privacy
- Preference options may include women-only, men-only or mixed groups, plus optional non-gender preferences such as luggage, accessibility, smoking policy and conversation preference.
- Make gender data voluntary, private and purpose-limited. Do not expose a student's gender or preference publicly. Apply compatibility rules on the server and explain when no match exists.
- A preference is a matching constraint, not a safety guarantee.
- Do not expose a user's exact live location before the group is confirmed and the trip is active.
- Allow users to stop sharing and leave a trip, with an appropriate event to the group.

## 7. Matching policy
Use deterministic constraints first; do not use an LLM to decide whether a ride is safe or compatible.

Hard constraints:
- Same verified campus cohort/eligibility policy.
- Time window overlap.
- Seat capacity after pending/accepted reservations are accounted for.
- User-selected group preferences are compatible.
- Maximum pickup walk and driver detour limits.
- Offer/request is active and not expired.

Soft score inputs:
- Road ETA from pickup to pickup.
- Detour added to driver's existing route.
- Passenger walking time to approved pickup point.
- Destination route overlap / destination offset.
- Departure-time difference.
- Number of stops and total added travel time.

Return an explanation: “Matched because pickup is 4 minutes away, departure differs by 8 minutes, and estimated detour is 6 minutes.” Values must come from actual route calculations. Keep weights/thresholds configurable and tune them from field tests.
