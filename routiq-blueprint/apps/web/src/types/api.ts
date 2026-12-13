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
    smsProvider?: string;
    storageProvider?: string;
    cacheProvider?: string;
  };
}

export type GroupPreference = "MIXED" | "WOMEN_ONLY" | "MEN_ONLY";
export type VehicleType = "TWO_WHEELER" | "THREE_WHEELER" | "FOUR_WHEELER" | "CAR" | "OTHER";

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
  preferredWheelerCount: number | null;
}

export interface StudentPreferences {
  genderOptional: string | null;
  groupPreference: GroupPreference;
  preferredWheelerCount: number | null;
  privacyFlagsJson: string;
}

export interface Vehicle {
  id: string;
  vehicleType: VehicleType;
  wheelerCount: number;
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

export interface MeetHalfwayCandidate {
  pickupPoint: PickupPoint;
  walkingDistanceMeters: number;
  walkingDurationSeconds: number;
  driverDetourSeconds: number;
  combinedCostSeconds: number;
}

export interface RideOffer {
  id: string;
  driverStudentId: string;
  driverDisplayName: string;
  vehicleId: string;
  vehicleType: VehicleType;
  wheelerCount: number;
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
  preferredWheelerCount: number | null;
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
  lockedFarePolicyJson: string | null;
  deviationAlertActive: boolean;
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
  routeDeviationAlertActive: boolean;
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
  escalationSmsSentAt: string | null;
}

export interface ContactVerificationDispatch {
  contactId: string;
  provider: string;
  dispatchStatus: string;
  expiresAt: string;
}

export interface SmsTripPass {
  id: string;
  groupId: string;
  senderStudentId: string;
  safetyContactId: string | null;
  recipientName: string;
  recipientPhoneE164: string;
  passCode: string;
  messageBody: string;
  provider: string;
  providerMessageId: string | null;
  status: "QUEUED" | "SENT" | "DELIVERED" | "FAILED";
  errorMessage: string | null;
  sentAt: string | null;
  expiresAt: string;
  createdAt: string;
}

export interface PresignedUploadIntent {
  id: string;
  studentId: string;
  purpose: "PROFILE_AVATAR" | "VEHICLE_DOC";
  objectKey: string;
  contentType: string;
  provider: string;
  uploadMethod: string;
  uploadUrl: string;
  requiredHeaders: Record<string, string>;
  status: "ISSUED" | "CONFIRMED" | "EXPIRED";
  expiresAt: string;
  createdAt: string;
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

export interface TimetableEntry {
  id: string;
  studentId: string;
  weekday: number;
  startTime: string;
  endTime: string;
  timezone: string;
  campusLabel: string;
  campusLat: number | null;
  campusLng: number | null;
  classLabel: string | null;
  createdAt: string;
}

export interface AutopilotSuggestion {
  entry: TimetableEntry;
  date: string;
  suggestedDepartureStart: string;
  suggestedDepartureEnd: string;
  candidateOffers: NearbyOfferCandidate[];
}

export interface RescueOutcome {
  requiresGroupChangeConfirmation: boolean;
  newRequest: RideRequest | null;
  candidateOffers: NearbyOfferCandidate[];
}

export interface DemandBucket {
  cellLat: number;
  cellLng: number;
  hourBucket: string;
  requestCount: number;
}

export interface DemandHeatmapResponse {
  minBucketThreshold: number;
  buckets: DemandBucket[];
}

export interface GreenScoreEstimate {
  completedSharedTrips: number;
  sharedKilometersEstimate: number;
  estimatedFuelSavedLiters: number;
  isEstimate: boolean;
  methodologyNote: string;
}
