# Routiq Security, Privacy and Safety Requirements

## 1. Authentication and authorization
- Use Firebase Authentication for email ownership verification.
- Backend verifies Firebase ID tokens using Firebase Admin SDK; never trust a UID or `emailVerified` boolean sent in a request body.
- Validate token signature, project/audience, issuer, expiry and verified-email status using the Admin SDK.
- Enforce university domain/eligibility on the server for every account creation and session.
- Keep domain allowlists configurable. A domain match proves control of an address, not current enrolment; support a roster/admin-approved eligibility check if required.
- All normal authenticated users have base `STUDENT` status. Trip role (`DRIVER` or `RIDER`) is contextual. Admin authorization is separate and audited.
- Use object-level authorization for every ride, group, location and contact endpoint.

## 2. Firebase email link vs numeric OTP
Firebase's standard web passwordless email flow sends a sign-in link containing a one-time code. A user does not normally type a six-digit numeric code into the Firebase web flow. If numeric OTP is a hard requirement, build a separate OTP challenge with:
- cryptographically secure random code;
- HMAC/hash storage, never plaintext;
- short expiry (e.g. 5 minutes);
- maximum attempts and resend cooldown;
- per-email/IP/device rate limits and abuse monitoring;
- one-time consumption and replay protection;
- generic responses that do not reveal whether an email is registered.

## 3. Location privacy
- Location permission is requested only when the user starts a relevant flow; explain why it is needed.
- Live location is off by default and only shared for a confirmed, active trip.
- Stop sharing on trip end/cancel or user opt-out.
- Only confirmed group members and authorized safety workflows can see active trip location.
- Never publish precise student movements in the demand heatmap.
- Expire raw location pings on a defined short retention schedule. Keep aggregate trip metrics only when they cannot be used to reconstruct an individual's movement.
- Do not collect background location in the PWA; the web client is best-effort while active.

## 4. Personal and sensitive preferences
- Keep gender and group preferences optional, private and purpose-limited.
- Do not show a student's private preference to other users.
- Do not infer gender from a name, photo or email.
- Users can change preferences and delete optional profile fields.
- Make clear that a group preference is not identity verification or a guarantee of safety.

## 5. Driver and vehicle trust
- Display only verified/approved vehicle fields needed to identify the car at pickup.
- Define what “verified driver” and “verified vehicle” mean before using those labels. Do not display verification badges without a real process.
- Allow reporting, blocking and removal from future matching.
- Do not expose personal phone/email by default. Use in-app contact relay or disclose only with explicit mutual consent.

## 6. Safe-arrival and emergency contact
- Contact details are private and visible only to the account holder and the specific authorized alert workflow.
- Verify the contact channel before enabling SMS escalation.
- Explain that alerts can fail due to network/provider issues and do not replace emergency services.
- Record consent, prompt time, response and escalation outcome.
- Provide an easy way to cancel an alert after the student confirms safety.

## 7. API and infrastructure security
- HTTPS/WSS only in production.
- Secrets in environment/secret manager, not source code or frontend bundles.
- Restrict public Mapbox tokens by origin and scope; keep server token secret.
- Validate input size, coordinates, time windows, pagination and uploaded content.
- Rate-limit sign-in, OTP, ride creation, matching, location pings and report endpoints.
- Protect WebSocket subscriptions with server-side group membership checks.
- Use parameterized SQL; inspect native GIS queries.
- Keep audit logs for admin actions and sensitive safety workflow access.
- Use dependency scanning, secret scanning and security headers.

## 8. Abuse and failure handling
- Detect repeated ride spam, fake requests, duplicate accounts and location spoofing patterns; route to review rather than silently banning on weak signals.
- Provide cancellation/no-show rules before the user confirms.
- Do not claim GPS or route deviation proves misconduct.
- Make provider outage, stale GPS and push/SMS delivery failure visible to users.
