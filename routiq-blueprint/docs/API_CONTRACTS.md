# Routiq Initial API Contract (proposed)

All endpoints are versioned under `/api/v1`. Authenticated calls use `Authorization: Bearer <Firebase ID token>`. Exact DTOs and validation annotations should be created with implementation; do not trust client-supplied ownership, role, fare, seat availability or match score.

## Identity and profile

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/me` | Resolve current verified student profile and permissions |
| `PATCH` | `/me/profile` | Update allowed profile fields |
| `GET` | `/me/preferences` | Read private matching preferences |
| `PUT` | `/me/preferences` | Update private preferences |
| `POST` | `/me/vehicles` | Register a vehicle owned by current student |

## Ride offers and requests

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/ride-offers` | Create and publish an offer after server validation |
| `GET` | `/ride-offers/{offerId}` | Read an offer if visibility/authorization permits |
| `POST` | `/ride-requests` | Create a passenger request |
| `GET` | `/ride-requests/{requestId}` | Read own request or authorized group context |
| `POST` | `/ride-offers/{offerId}/match-search` | Find compatible requests/candidates |
| `GET` | `/match-proposals/{proposalId}` | Review route, cost cap and compatibility explanation |
| `POST` | `/match-proposals/{proposalId}/accept` | Accept as authorized participant/driver |
| `POST` | `/match-proposals/{proposalId}/decline` | Decline proposal |

## Group and active trip

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/groups/{groupId}` | Read confirmed group for members |
| `POST` | `/groups/{groupId}/cancel` | Cancel/withdraw with policy validation |
| `POST` | `/groups/{groupId}/start` | Driver starts the trip |
| `POST` | `/groups/{groupId}/complete` | Driver completes trip |
| `POST` | `/groups/{groupId}/members/{memberId}/pickup` | Confirm passenger pickup |
| `POST` | `/groups/{groupId}/members/{memberId}/dropoff` | Confirm passenger drop-off |
| `POST` | `/groups/{groupId}/location-pings` | Submit active trip location ping |
| `GET` | `/groups/{groupId}/route` | Get authorized route snapshot/steps |
| `POST` | `/groups/{groupId}/safe-arrival-response` | Respond to arrival prompt |

## GIS and discovery

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/pickup-points?near=...` | List approved pickup points near a coordinate |
| `GET` | `/routes/estimate` | Server-side route estimate for a permitted preview |
| `GET` | `/demand/heatmap` | Privacy-filtered aggregate demand tiles |

## Admin and safety

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/reports` | Report a user/trip |
| `POST` | `/blocks` | Block another student |
| `GET` | `/admin/reports` | Admin-only moderation queue |
| `PATCH` | `/admin/students/{studentId}/status` | Admin-only account restriction with reason |
| `POST` | `/admin/pickup-points` | Admin-only add/update verified pickup point |

## Idempotency and errors
For create/join/accept/start/cancel operations, accept an `Idempotency-Key` header and persist the result for a bounded period. Return stable error codes such as `SEAT_CAPACITY_REACHED`, `OFFER_EXPIRED`, `PREFERENCE_MISMATCH`, `GROUP_NOT_CONFIRMED`, `LOCATION_SHARING_NOT_ACTIVE`, `NOT_GROUP_MEMBER`, `ROUTE_UNAVAILABLE` and `RATE_LIMITED`.

Never return another student's private email, phone, emergency contact, exact home location or raw historical location pings.
