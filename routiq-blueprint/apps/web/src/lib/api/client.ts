import { getPublicEnv } from "@/lib/env";
import type {
  AutopilotSuggestion,
  ContactVerificationDispatch,
  DemandHeatmapResponse,
  GreenScoreEstimate,
  GroupPreference,
  GroupRouteView,
  HealthResponse,
  MatchProposal,
  MeetHalfwayCandidate,
  MemberLocationView,
  NearbyOfferCandidate,
  NotificationItem,
  PickupPoint,
  PingReceipt,
  PresignedUploadIntent,
  ReportRecord,
  RescueOutcome,
  RideGroupDetail,
  RideOffer,
  RideRequest,
  RouteEstimate,
  SafetyCheckin,
  SafetyContact,
  SmsTripPass,
  StudentMe,
  StudentPreferences,
  TimetableEntry,
  Vehicle,
  VehicleType,
} from "@/types/api";

export class ApiClientError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string
  ) {
    super(message);
    this.name = "ApiClientError";
  }
}

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  token?: string;
  idempotencyKey?: string;
  body?: unknown;
  signal?: AbortSignal;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { apiBaseUrl } = getPublicEnv();
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;
  const headers: Record<string, string> = {
    Accept: "application/json",
  };

  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (options.token) {
    headers.Authorization = `Bearer ${options.token}`;
  }
  if (options.idempotencyKey) {
    headers["Idempotency-Key"] = options.idempotencyKey;
  }

  const response = await fetch(`${apiBaseUrl}${normalizedPath}`, {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    signal: options.signal,
    cache: "no-store",
  });

  if (!response.ok) {
    let code = "HTTP_ERROR";
    let message = `Request failed with status ${response.status}`;
    try {
      const parsed = (await response.json()) as { code?: string; message?: string };
      if (parsed.code) code = parsed.code;
      if (parsed.message) message = parsed.message;
    } catch {
      // Ignore non-JSON error payloads.
    }
    throw new ApiClientError(response.status, code, message);
  }

  if (response.status === 204 || response.headers.get("content-length") === "0") {
    return undefined as T;
  }
  const text = await response.text();
  return text ? (JSON.parse(text) as T) : (undefined as T);
}

export function fetchBackendHealth(signal?: AbortSignal): Promise<HealthResponse> {
  return apiRequest<HealthResponse>("/health", { signal });
}

export function fetchMe(token: string): Promise<StudentMe> {
  return apiRequest<StudentMe>("/me", { token });
}

export function updateMyProfile(
  token: string,
  payload: { displayName?: string; avatarRef?: string; acceptTerms?: boolean }
): Promise<StudentMe> {
  return apiRequest<StudentMe>("/me/profile", { method: "PATCH", token, body: payload });
}

export function fetchMyPreferences(token: string): Promise<StudentPreferences> {
  return apiRequest<StudentPreferences>("/me/preferences", { token });
}

export function updateMyPreferences(
  token: string,
  payload: {
    genderOptional?: string;
    groupPreference: GroupPreference;
    preferredWheelerCount?: number | null;
    privacyFlagsJson?: string;
  }
): Promise<StudentPreferences> {
  return apiRequest<StudentPreferences>("/me/preferences", { method: "PUT", token, body: payload });
}

export function fetchMyVehicles(token: string): Promise<Vehicle[]> {
  return apiRequest<Vehicle[]>("/me/vehicles", { token });
}

export function registerVehicle(
  token: string,
  payload: {
    vehicleType: VehicleType;
    wheelerCount?: number;
    makeModel?: string;
    color: string;
    registrationLast4?: string;
    seatCapacity: number;
  }
): Promise<Vehicle> {
  return apiRequest<Vehicle>("/me/vehicles", { method: "POST", token, body: payload });
}

export function fetchPickupPointsNear(
  token: string,
  nearLat: number,
  nearLng: number,
  radiusMeters = 5000
): Promise<PickupPoint[]> {
  const qs = new URLSearchParams({
    nearLat: String(nearLat),
    nearLng: String(nearLng),
    radiusMeters: String(radiusMeters),
  });
  return apiRequest<PickupPoint[]>(`/pickup-points?${qs.toString()}`, { token });
}

export function fetchMeetHalfway(
  token: string,
  params: {
    driverOriginLat: number;
    driverOriginLng: number;
    driverDestLat: number;
    driverDestLng: number;
    riderLat: number;
    riderLng: number;
    radiusMeters?: number;
  }
): Promise<MeetHalfwayCandidate[]> {
  const qs = new URLSearchParams({
    driverOriginLat: String(params.driverOriginLat),
    driverOriginLng: String(params.driverOriginLng),
    driverDestLat: String(params.driverDestLat),
    driverDestLng: String(params.driverDestLng),
    riderLat: String(params.riderLat),
    riderLng: String(params.riderLng),
    radiusMeters: String(params.radiusMeters ?? 2500),
  });
  return apiRequest<MeetHalfwayCandidate[]>(`/pickup-points/meet-halfway?${qs.toString()}`, { token });
}

export function createRideOffer(
  token: string,
  payload: {
    vehicleId: string;
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    originLabel: string;
    destinationLabel: string;
    departureStart: string;
    departureEnd: string;
    seatsTotal: number;
    maxDetourSeconds: number;
    groupPreference: GroupPreference;
  },
  idempotencyKey: string
): Promise<RideOffer> {
  return apiRequest<RideOffer>("/ride-offers", { method: "POST", token, idempotencyKey, body: payload });
}

export function fetchMyOffers(token: string): Promise<RideOffer[]> {
  return apiRequest<RideOffer[]>("/ride-offers/mine", { token });
}

export function findNearbyOffers(
  token: string,
  params: {
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    windowStart: string;
    windowEnd: string;
    radiusMeters?: number;
    seatsNeeded?: number;
    preferredWheelerCount?: number | null;
  }
): Promise<NearbyOfferCandidate[]> {
  const qs = new URLSearchParams({
    originLat: String(params.originLat),
    originLng: String(params.originLng),
    destLat: String(params.destLat),
    destLng: String(params.destLng),
    windowStart: params.windowStart,
    windowEnd: params.windowEnd,
    radiusMeters: String(params.radiusMeters ?? 3000),
    seatsNeeded: String(params.seatsNeeded ?? 1),
  });
  if (params.preferredWheelerCount) {
    qs.set("preferredWheelerCount", String(params.preferredWheelerCount));
  }
  return apiRequest<NearbyOfferCandidate[]>(`/ride-offers/nearby?${qs.toString()}`, { token });
}

export function createRideRequest(
  token: string,
  payload: {
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    originLabel: string;
    destinationLabel: string;
    windowStart: string;
    windowEnd: string;
    seatsNeeded: number;
    maxWalkMeters: number;
    preferredWheelerCount?: number | null;
  },
  idempotencyKey: string
): Promise<RideRequest> {
  return apiRequest<RideRequest>("/ride-requests", { method: "POST", token, idempotencyKey, body: payload });
}

export function fetchMyRequests(token: string): Promise<RideRequest[]> {
  return apiRequest<RideRequest[]>("/ride-requests/mine", { token });
}

export function fetchRouteEstimate(
  token: string,
  originLat: number,
  originLng: number,
  destLat: number,
  destLng: number
): Promise<RouteEstimate> {
  const qs = new URLSearchParams({
    originLat: String(originLat),
    originLng: String(originLng),
    destLat: String(destLat),
    destLng: String(destLng),
  });
  return apiRequest<RouteEstimate>(`/routes/estimate?${qs.toString()}`, { token });
}

export function searchOfferMatches(token: string, offerId: string, radiusMeters = 3000): Promise<MatchProposal[]> {
  return apiRequest<MatchProposal[]>(`/ride-offers/${offerId}/match-search?radiusMeters=${radiusMeters}`, {
    method: "POST",
    token,
  });
}

export function fetchMyProposals(token: string): Promise<MatchProposal[]> {
  return apiRequest<MatchProposal[]>("/match-proposals/mine", { token });
}

export function fetchProposal(token: string, proposalId: string): Promise<MatchProposal> {
  return apiRequest<MatchProposal>(`/match-proposals/${proposalId}`, { token });
}

export function acceptProposal(token: string, proposalId: string, idempotencyKey: string): Promise<MatchProposal> {
  return apiRequest<MatchProposal>(`/match-proposals/${proposalId}/accept`, {
    method: "POST",
    token,
    idempotencyKey,
  });
}

export function declineProposal(token: string, proposalId: string): Promise<MatchProposal> {
  return apiRequest<MatchProposal>(`/match-proposals/${proposalId}/decline`, { method: "POST", token });
}

export function fetchMyGroups(token: string): Promise<RideGroupDetail[]> {
  return apiRequest<RideGroupDetail[]>("/groups/mine", { token });
}

export function fetchGroup(token: string, groupId: string): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}`, { token });
}

export function cancelGroupParticipation(
  token: string,
  groupId: string,
  idempotencyKey: string
): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}/cancel`, { method: "POST", token, idempotencyKey });
}

export function startTrip(token: string, groupId: string, idempotencyKey: string): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}/start`, { method: "POST", token, idempotencyKey });
}

export function markMemberPickup(token: string, groupId: string, memberId: string): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}/members/${memberId}/pickup`, { method: "POST", token });
}

export function markMemberDropoff(token: string, groupId: string, memberId: string): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}/members/${memberId}/dropoff`, { method: "POST", token });
}

export function completeTrip(token: string, groupId: string, idempotencyKey: string): Promise<RideGroupDetail> {
  return apiRequest<RideGroupDetail>(`/groups/${groupId}/complete`, { method: "POST", token, idempotencyKey });
}

export function fetchGroupRoute(token: string, groupId: string): Promise<GroupRouteView> {
  return apiRequest<GroupRouteView>(`/groups/${groupId}/route`, { token });
}

export function submitLocationPing(
  token: string,
  groupId: string,
  payload: {
    latitude: number;
    longitude: number;
    accuracyMeters: number;
    sequenceNumber: number;
    recordedAt: string;
  }
): Promise<PingReceipt> {
  return apiRequest<PingReceipt>(`/groups/${groupId}/location-pings`, {
    method: "POST",
    token,
    body: payload,
  });
}

export function stopLocationSharing(token: string, groupId: string): Promise<void> {
  return apiRequest<void>(`/groups/${groupId}/location-sharing/stop`, { method: "POST", token });
}

export function dismissRouteDeviation(token: string, groupId: string): Promise<void> {
  return apiRequest<void>(`/groups/${groupId}/route-deviation/dismiss`, { method: "POST", token });
}

export function fetchLatestLocations(token: string, groupId: string): Promise<MemberLocationView[]> {
  return apiRequest<MemberLocationView[]>(`/groups/${groupId}/location-latest`, { token });
}

export function fetchMyNotifications(token: string): Promise<NotificationItem[]> {
  return apiRequest<NotificationItem[]>("/me/notifications", { token });
}

export function markNotificationRead(token: string, notificationId: string): Promise<void> {
  return apiRequest<void>(`/me/notifications/${notificationId}/read`, { method: "POST", token });
}

export function submitReport(
  token: string,
  payload: { subjectStudentId: string; groupId?: string; reason: string; details?: string }
): Promise<ReportRecord> {
  return apiRequest<ReportRecord>("/reports", { method: "POST", token, body: payload });
}

export function blockStudent(token: string, blockedStudentId: string): Promise<void> {
  return apiRequest<void>("/blocks", { method: "POST", token, body: { blockedStudentId } });
}

export function fetchSafetyContacts(token: string): Promise<SafetyContact[]> {
  return apiRequest<SafetyContact[]>("/me/safety-contacts", { token });
}

export function addSafetyContact(
  token: string,
  payload: { contactName: string; contactPhoneE164: string; smsConsentGranted: boolean }
): Promise<SafetyContact> {
  return apiRequest<SafetyContact>("/me/safety-contacts", { method: "POST", token, body: payload });
}

export function requestSafetyContactVerification(
  token: string,
  contactId: string
): Promise<ContactVerificationDispatch> {
  return apiRequest<ContactVerificationDispatch>(`/me/safety-contacts/${contactId}/verify/request`, {
    method: "POST",
    token,
  });
}

export function confirmSafetyContactVerification(
  token: string,
  contactId: string,
  code: string
): Promise<SafetyContact> {
  return apiRequest<SafetyContact>(`/me/safety-contacts/${contactId}/verify/confirm`, {
    method: "POST",
    token,
    body: { code },
  });
}

export function sendSmsTripPass(
  token: string,
  groupId: string,
  safetyContactId: string,
  idempotencyKey: string
): Promise<SmsTripPass> {
  return apiRequest<SmsTripPass>(`/groups/${groupId}/trip-pass/sms`, {
    method: "POST",
    token,
    idempotencyKey,
    body: { safetyContactId },
  });
}

export function fetchSmsTripPasses(token: string, groupId: string): Promise<SmsTripPass[]> {
  return apiRequest<SmsTripPass[]>(`/groups/${groupId}/trip-pass/sms`, { token });
}

export function presignMediaUpload(
  token: string,
  purpose: "PROFILE_AVATAR" | "VEHICLE_DOC",
  contentType: string
): Promise<PresignedUploadIntent> {
  return apiRequest<PresignedUploadIntent>("/me/uploads/presign", {
    method: "POST",
    token,
    body: { purpose, contentType },
  });
}

export function confirmMediaUpload(token: string, intentId: string): Promise<void> {
  return apiRequest<void>(`/me/uploads/${intentId}/confirm`, { method: "POST", token });
}

export function fetchSafeArrival(token: string, groupId: string): Promise<SafetyCheckin> {
  return apiRequest<SafetyCheckin>(`/groups/${groupId}/safe-arrival`, { token });
}

export function respondSafeArrival(
  token: string,
  groupId: string,
  outcome: "SAFE_CONFIRMED" | "CANCELLED"
): Promise<SafetyCheckin> {
  return apiRequest<SafetyCheckin>(`/groups/${groupId}/safe-arrival-response`, {
    method: "POST",
    token,
    body: { outcome },
  });
}

export function fetchTimetable(token: string): Promise<TimetableEntry[]> {
  return apiRequest<TimetableEntry[]>("/timetable", { token });
}

export function addTimetableEntry(
  token: string,
  payload: {
    weekday: number;
    startTime: string;
    endTime: string;
    timezone?: string;
    campusLabel: string;
    campusLat?: number;
    campusLng?: number;
    classLabel?: string;
  }
): Promise<TimetableEntry> {
  return apiRequest<TimetableEntry>("/timetable", { method: "POST", token, body: payload });
}

export function deleteTimetableEntry(token: string, entryId: string): Promise<void> {
  return apiRequest<void>(`/timetable/${entryId}`, { method: "DELETE", token });
}

export function fetchAutopilotSuggestions(
  token: string,
  originLat: number,
  originLng: number,
  date?: string
): Promise<AutopilotSuggestion[]> {
  const qs = new URLSearchParams({
    originLat: String(originLat),
    originLng: String(originLng),
  });
  if (date) qs.set("date", date);
  return apiRequest<AutopilotSuggestion[]>(`/timetable/autopilot-suggestions?${qs.toString()}`, { token });
}

export function rescueMissedClass(
  token: string,
  payload: {
    originLat: number;
    originLng: number;
    destLat: number;
    destLng: number;
    originLabel: string;
    destinationLabel: string;
    newWindowStart: string;
    newWindowEnd: string;
    seatsNeeded: number;
    maxWalkMeters: number;
    radiusMeters: number;
    preferredWheelerCount?: number | null;
    existingGroupId?: string;
    confirmLeaveExistingGroup: boolean;
  },
  idempotencyKey: string
): Promise<RescueOutcome> {
  return apiRequest<RescueOutcome>("/timetable/rescue", {
    method: "POST",
    token,
    idempotencyKey,
    body: payload,
  });
}

export function fetchDemandHeatmap(token: string): Promise<DemandHeatmapResponse> {
  return apiRequest<DemandHeatmapResponse>("/demand/heatmap", { token });
}

export function fetchMyGreenScore(token: string): Promise<GreenScoreEstimate> {
  return apiRequest<GreenScoreEstimate>("/me/green-score", { token });
}

export function fetchCampusGreenScore(token: string): Promise<GreenScoreEstimate> {
  return apiRequest<GreenScoreEstimate>("/analytics/campus-green-score", { token });
}

export function fetchAdminReports(token: string): Promise<ReportRecord[]> {
  return apiRequest<ReportRecord[]>("/admin/reports", { token });
}

export function updateAdminStudentStatus(
  token: string,
  studentId: string,
  payload: { status: "ACTIVE" | "SUSPENDED" | "DEACTIVATED"; reason: string }
): Promise<void> {
  return apiRequest<void>(`/admin/students/${studentId}/status`, { method: "PATCH", token, body: payload });
}

export function createVerifiedPickupPoint(
  token: string,
  payload: {
    name: string;
    latitude: number;
    longitude: number;
    source: string;
    accessNotes?: string;
    activeHours?: string;
  }
): Promise<{ id: string }> {
  return apiRequest<{ id: string }>("/admin/pickup-points", { method: "POST", token, body: payload });
}
