export interface ApiError {
  code: string;
  message: string;
  correlationId: string | null;
  timestamp: string;
}

export interface HealthResponse {
  status: string;
  service: string;
  timestamp: string;
  config: {
    firebaseAuthEnabled: boolean;
    mapboxServerTokenConfigured: boolean;
    locationRetentionHours: number;
  };
}

export type GroupPreference = "MIXED" | "WOMEN_ONLY" | "MEN_ONLY";

export interface StudentMe {
  id: string;
  universityEmail: string;
  role: "STUDENT" | "ADMIN";
  status: "ACTIVE" | "SUSPENDED" | "DEACTIVATED";
  verifiedAt: string;
  termsAcceptedAt: string | null;
  displayName: string;
  avatarRef: string | null;
  groupPreference: GroupPreference;
}

export interface StudentPreferences {
  genderOptional: string | null;
  groupPreference: GroupPreference;
  privacyFlagsJson: string;
}

export interface Vehicle {
  id: string;
  vehicleType: "CAR" | "TWO_WHEELER";
  makeModel: string | null;
  color: string;
  registrationLast4: string | null;
  verificationStatus: "UNVERIFIED" | "PENDING" | "VERIFIED" | "REJECTED";
  seatCapacity: number;
  createdAt: string;
}

export interface PickupPoint {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  verificationState: string;
  source: string;
  accessNotes: string | null;
  activeHours: string | null;
  distanceMeters: number;
}

export interface RideOffer {
  id: string;
  driverStudentId: string;
  driverDisplayName: string;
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
  seatsAvailable: number;
  maxDetourSeconds: number;
  groupPreference: GroupPreference;
  status: string;
  createdAt: string;
}

export interface NearbyOfferCandidate {
  offer: RideOffer;
  originProximityMeters: number;
  destinationProximityMeters: number;
}

export interface RideRequest {
  id: string;
  riderStudentId: string;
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
  status: string;
  createdAt: string;
}

export interface RouteEstimate {
  provider: string;
  profile: string;
  distanceMeters: number;
  durationSeconds: number;
  coordinatesLngLat: [number, number][];
  payloadHash: string;
}

export interface MatchProposal {
  id: string;
  offerId: string;
  requestId: string;
  driverStudentId: string;
  riderStudentId: string;
  driverDisplayName: string;
  riderDisplayName: string;
  originLabel: string;
  destinationLabel: string;
  pickupPointId: string | null;
  routeSnapshotId: string | null;
  confirmedGroupId: string | null;
  score: number;
  explanationJson: string;
  detourSeconds: number;
  walkMeters: number;
  estimatedCostCapInr: number | null;
  driverAcceptedAt: string | null;
  riderAcceptedAt: string | null;
  expiresAt: string;
  status: string;
  createdAt: string;
}

export interface RideGroupMember {
  id: string;
  studentId: string;
  displayName: string;
  tripRole: "DRIVER" | "RIDER";
  seatsReserved: number;
  pickupPointId: string | null;
  memberStatus: string;
  sharingEnabled: boolean;
  pickedUpAt: string | null;
  droppedOffAt: string | null;
}

export interface RideGroupDetail {
  id: string;
  offerId: string;
  routeSnapshotId: string | null;
  status: "CONFIRMED" | "IN_PROGRESS" | "COMPLETED" | "CANCELLED";
  originLabel: string;
  destinationLabel: string;
  originLat: number;
  originLng: number;
  destLat: number;
  destLng: number;
  departureStart: string;
  departureEnd: string;
  startedAt: string | null;
  completedAt: string | null;
  createdAt: string;
  members: RideGroupMember[];
}

export interface GroupRouteView {
  provider: string;
  profile: string;
  distanceMeters: number;
  durationSeconds: number;
  geoJsonLineString: string | null;
  coordinatesLngLat: [number, number][] | null;
  fetchedAt: string;
}

export interface PingReceipt {
  accepted: boolean;
  highQuality: boolean;
  withinPickupGeofence: boolean;
  freshness: string;
  expiresAt: string;
}

export interface MemberLocationView {
  studentId: string;
  displayName: string;
  tripRole: "DRIVER" | "RIDER";
  sharingEnabled: boolean;
  freshness: "LIVE" | "STALE" | "SHARING_PAUSED";
  latitude: number | null;
  longitude: number | null;
  accuracyMeters: number | null;
  recordedAt: string | null;
}

export interface SafetyContact {
  id: string;
  studentId: string;
  contactName: string;
  contactPhoneE164: string;
  verifiedAt: string | null;
  smsConsentGranted: boolean;
  createdAt: string;
}

export interface SafetyCheckin {
  id: string;
  groupId: string;
  studentId: string;
  promptedAt: string;
  responseAt: string | null;
  outcome: "PENDING" | "SAFE_CONFIRMED" | "ESCALATED" | "CANCELLED";
}

export interface NotificationItem {
  id: string;
  recipientStudentId: string;
  notificationType: string;
  payloadJson: string;
  readAt: string | null;
  createdAt: string;
}

export interface ReportRecord {
  id: string;
  reporterStudentId: string;
  subjectStudentId: string;
  groupId: string | null;
  reason: string;
  details: string | null;
  status: string;
  createdAt: string;
}
